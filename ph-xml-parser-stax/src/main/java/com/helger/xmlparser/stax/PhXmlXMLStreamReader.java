/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.xmlparser.stax;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;

import javax.xml.namespace.NamespaceContext;
import javax.xml.namespace.QName;
import javax.xml.stream.Location;
import javax.xml.stream.XMLReporter;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.events.EntityDeclaration;
import javax.xml.stream.events.NotationDeclaration;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dtd.Dtd;
import com.helger.xmlparser.dtd.DtdEntityDecl;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.parser.IDtdListener;
import com.helger.xmlparser.parser.SymbolTable;
import com.helger.xmlparser.parser.UriHelper;
import com.helger.xmlparser.parser.XmlName;
import com.helger.xmlparser.parser.XmlParserSettings;
import com.helger.xmlparser.parser.XmlScanner;

/**
 * The StAX {@link XMLStreamReader} of ph-xml-parser: a loop over the pull {@link XmlScanner}, like
 * the SAX reader. Character data is handed out without copying ({@link #getTextCharacters()} is the
 * scanner's buffer), except when coalescing.
 * <p>
 * Where the StAX specification leaves the behaviour open, it follows the JDK's implementation:
 * CDATA sections are reported as CHARACTERS unless the JDK property
 * {@value PhXmlXMLInputFactory#PROPERTY_REPORT_CDATA_EVENT} is set; white space in element content
 * is SPACE (also without validation); with entity references not replaced, a reference to an
 * internal entity is an ENTITY_REFERENCE whose text is the replacement text, while external
 * entities are still read; the DTD event's text is the document type declaration as written. See
 * <code>docs/jdk-differences.md</code> for the deviations.
 * <p>
 * Errors: a fatal error is an {@link XMLStreamException} with the location of the error, after
 * which the reader cannot go on. When validating, validity errors go to the {@link XMLReporter}
 * (type "ERROR"); without a reporter, the first one is thrown as {@link XMLStreamException}.
 * Warnings only go to the reporter.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class PhXmlXMLStreamReader implements XMLStreamReader
{
  /** Property name of the list of entity declarations (StAX, DTD event) */
  public static final String PROPERTY_ENTITIES = "javax.xml.stream.entities";
  /** Property name of the list of notation declarations (StAX, DTD event) */
  public static final String PROPERTY_NOTATIONS = "javax.xml.stream.notations";

  private static final String [] EVENT_NAMES = { "",
                                                 "START_ELEMENT",
                                                 "END_ELEMENT",
                                                 "PROCESSING_INSTRUCTION",
                                                 "CHARACTERS",
                                                 "COMMENT",
                                                 "SPACE",
                                                 "START_DOCUMENT",
                                                 "END_DOCUMENT",
                                                 "ENTITY_REFERENCE",
                                                 "ATTRIBUTE",
                                                 "DTD",
                                                 "CDATA",
                                                 "NAMESPACE",
                                                 "NOTATION_DECLARATION",
                                                 "ENTITY_DECLARATION" };

  private final StaxReaderConfig m_aConfig;
  private final XmlScanner m_aScanner;
  private final boolean m_bNamespaceAware;
  private final boolean m_bReplacing;
  private final boolean m_bCoalescing;
  private final boolean m_bReportCData;

  // the document's XML declaration, kept for the whole parse
  private final String m_sVersion;
  private final String m_sEncoding;
  private final String m_sDeclaredEncoding;
  private final boolean m_bStandalone;
  private final boolean m_bStandaloneSet;

  private int m_nEventType = START_DOCUMENT;
  // the scanner's inputs are released at the end of the document, after a fatal error and on close
  private boolean m_bReleased;
  private boolean m_bFailed;
  // a token the scanner returned while coalescing, not yet turned into an event; 0 if none
  private int m_nPendingToken;
  // non-replacing mode: the nesting of entity boundaries still to be skipped after an
  // ENTITY_REFERENCE event (its content was read by the scanner, but is not reported)
  private int m_nSkipEntityDepth;
  // a CDATA section was started and no character data was read in it yet
  private boolean m_bEmptyCData;

  // text of the current event: a range of the scanner's buffer, or of m_aCoalesced
  private char [] m_aText;
  private int m_nTextStart;
  private int m_nTextLen;
  private String m_sText;
  private char [] m_aCoalesced = new char [256];

  // the entity of an ENTITY_REFERENCE event
  private String m_sEntityRefName;

  // DTD event
  private String m_sDtdText;
  private List <EntityDeclaration> m_aEntities;
  private List <NotationDeclaration> m_aNotations;

  /**
   * Collects the entity and notation declarations of the DTD for the DTD event. System IDs are
   * reported as written (the reader's settings do not resolve them), as the JDK does.
   */
  @NotThreadSafe ("uses the state of the enclosing reader")
  private final class DeclarationCollector implements IDtdListener
  {
    @Override
    public void internalEntityDecl (final String sName, final String sValue)
    {
      m_aEntities.add (new StaxEntityDeclaration (sName, sValue, null, null, null, null));
    }

    @Override
    public void externalEntityDecl (final String sName, final String sPublicID, final String sSystemID)
    {
      m_aEntities.add (new StaxEntityDeclaration (sName,
                                                  null,
                                                  sPublicID,
                                                  sSystemID,
                                                  null,
                                                  m_aScanner.getCurrentBaseURI ()));
    }

    @Override
    public void unparsedEntityDecl (final String sName,
                                    final String sPublicID,
                                    final String sSystemID,
                                    final String sNotationName)
    {
      m_aEntities.add (new StaxEntityDeclaration (sName,
                                                  null,
                                                  sPublicID,
                                                  sSystemID,
                                                  sNotationName,
                                                  m_aScanner.getCurrentBaseURI ()));
    }

    @Override
    public void notationDecl (final String sName, final String sPublicID, final String sSystemID)
    {
      m_aNotations.add (new StaxNotationDeclaration (sName, sPublicID, sSystemID));
    }
  }

  /**
   * Validity errors and warnings go to the reporter; without one, a validity error is thrown. Fatal
   * errors are thrown by the scanner itself.
   */
  @NotThreadSafe ("uses the state of the enclosing reader")
  private final class ReporterErrorHandler implements ErrorHandler
  {
    private void _report (@NonNull final SAXParseException ex, @NonNull final String sType) throws SAXException
    {
      final XMLReporter aReporter = m_aConfig.getReporter ();
      try
      {
        aReporter.report (ex.getMessage (), sType, ex, StaxLocation.of (ex));
      }
      catch (final XMLStreamException ex2)
      {
        throw new StaxWrappedException (ex2);
      }
    }

    public void warning (final SAXParseException ex) throws SAXException
    {
      if (m_aConfig.getReporter () != null)
        _report (ex, "WARNING");
    }

    public void error (final SAXParseException ex) throws SAXException
    {
      if (m_aConfig.getReporter () == null)
        throw ex;
      _report (ex, "ERROR");
    }

    public void fatalError (final SAXParseException ex)
    {
      // thrown by the scanner after this call
    }
  }

  /**
   * Constructor. Opens the document and reads its XML declaration.
   *
   * @param aConfig
   *        The configuration from the factory. May not be <code>null</code>.
   * @param aSrc
   *        The input. The reader closes what it opens itself (a system ID only); streams given by
   *        the caller are expected to be protected against closing by the factory.
   * @throws XMLStreamException
   *         on an error in the XML declaration or the encoding, or a read error
   */
  PhXmlXMLStreamReader (@NonNull final StaxReaderConfig aConfig,
                        @NonNull final InputSource aSrc) throws XMLStreamException
  {
    m_aConfig = aConfig;
    m_bNamespaceAware = aConfig.isNamespaceAware ();
    m_bCoalescing = aConfig.isCoalescing ();
    // as with the JDK, coalescing replaces entity references whatever
    // IS_REPLACING_ENTITY_REFERENCES
    // says (the property itself keeps the value set)
    m_bReplacing = aConfig.isReplacingEntityReferences () || m_bCoalescing;
    m_bReportCData = aConfig.isReportCDataEvent () && !m_bCoalescing;
    // the previous reader of this thread with the same configuration left its scanner with buffers
    // and symbol tables; a new one is only created the first time (or if it was collected)
    XmlScanner aScanner = aConfig.takeIdleScanner ();
    if (aScanner == null)
    {
      final XmlParserSettings aSettings = aConfig.getSettingsCopy ();
      final EParserFlavour eFlavour = aSettings.getFlavour ();
      aScanner = new XmlScanner (aSettings,
                                 new SymbolTable (eFlavour.getSymbolTableCapacity (),
                                                  eFlavour.getSymbolTableRetained ()));
    }
    m_aScanner = aScanner;
    m_aScanner.setErrorHandler (new ReporterErrorHandler ());
    if (aConfig.isSupportDtd ())
    {
      m_aEntities = new ArrayList <> ();
      m_aNotations = new ArrayList <> ();
      m_aScanner.setDtdListener (new DeclarationCollector ());
    }
    else
    {
      // as with the JDK: no entity list, an empty notation list
      m_aNotations = new ArrayList <> ();
      m_aScanner.setDtdListener (null);
    }
    try
    {
      m_aScanner.setInput (aSrc);
    }
    catch (final IOException | SAXException | RuntimeException ex)
    {
      throw _fail (ex);
    }
    m_sVersion = m_aScanner.hasXmlDeclaration () ? m_aScanner.getXMLVersion () : null;
    m_sEncoding = m_aScanner.getDocumentEncoding ();
    m_sDeclaredEncoding = m_aScanner.getDeclaredEncoding ();
    m_bStandalone = m_aScanner.isStandalone ();
    m_bStandaloneSet = m_aScanner.hasStandaloneDeclaration ();
  }

  private void _release ()
  {
    if (!m_bReleased)
    {
      m_bReleased = true;
      // closes the open inputs; the caller's streams are protected by the factory
      m_aScanner.reset ();
    }
  }

  /**
   * Converts an exception of the scanner into the exception the caller gets, and releases the
   * inputs: the reader cannot go on after it.
   *
   * @param ex
   *        The exception. May not be <code>null</code>.
   * @return The exception to throw for checked exceptions
   */
  @NonNull
  private XMLStreamException _fail (@NonNull final Exception ex)
  {
    // the position before the inputs are released
    final Location aLocation = m_bReleased ? StaxLocation.UNKNOWN : StaxLocation.of (m_aScanner);
    m_bFailed = true;
    _release ();
    if (ex instanceof final RuntimeException aRTEx)
      throw aRTEx;
    if (ex instanceof final StaxWrappedException aWrapped)
      return aWrapped.getWrapped ();
    if (ex instanceof final SAXParseException aSPEx)
      return new XMLStreamException (aSPEx.getMessage (), StaxLocation.of (aSPEx), aSPEx);
    if (ex.getCause () instanceof final StaxWrappedException aWrapped)
      return aWrapped.getWrapped ();
    return new XMLStreamException (ex.getMessage (), aLocation, ex);
  }

  private void _setScannerText ()
  {
    m_aText = m_aScanner.getTextBuffer ();
    m_nTextStart = m_aScanner.getTextStart ();
    m_nTextLen = m_aScanner.getTextLength ();
    m_sText = null;
  }

  private void _setStringText (@Nullable final String s)
  {
    m_sText = s;
    m_aText = s == null ? new char [0] : s.toCharArray ();
    m_nTextStart = 0;
    m_nTextLen = m_aText.length;
  }

  private void _appendCoalesced (final char @NonNull [] aBuf, final int nStart, final int nLen)
  {
    if (m_nTextLen + nLen > m_aCoalesced.length)
      m_aCoalesced = Arrays.copyOf (m_aCoalesced, Math.max (m_aCoalesced.length * 2, m_nTextLen + nLen));
    System.arraycopy (aBuf, nStart, m_aCoalesced, m_nTextLen, nLen);
    m_nTextLen += nLen;
    // the array may have been replaced
    m_aText = m_aCoalesced;
  }

  /**
   * Coalescing: copies the current text token (if <code>bWithCurrent</code>) and all directly
   * following ones of the same kind (character data or white space in element content), including
   * CDATA sections, also empty ones. The scanner then stands on the token after them, which becomes
   * the pending token.
   */
  private void _coalesce (final boolean bSpace, final boolean bWithCurrent) throws IOException, SAXException
  {
    m_aText = m_aCoalesced;
    m_nTextStart = 0;
    m_nTextLen = 0;
    m_sText = null;
    if (bWithCurrent)
      _appendCoalesced (m_aScanner.getTextBuffer (), m_aScanner.getTextStart (), m_aScanner.getTextLength ());

    while (true)
    {
      final int nToken = m_aScanner.next ();
      if (nToken == XmlScanner.CHARACTERS && m_aScanner.isIgnorableWhitespace () == bSpace)
      {
        _appendCoalesced (m_aScanner.getTextBuffer (), m_aScanner.getTextStart (), m_aScanner.getTextLength ());
      }
      else
        if (!bSpace && (nToken == XmlScanner.START_CDATA || nToken == XmlScanner.END_CDATA))
        {
          // the boundaries of a CDATA section within the text run
        }
        else
        {
          m_nPendingToken = nToken;
          return;
        }
    }
  }

  private void _setDtd ()
  {
    final Dtd aDtd = m_aScanner.getDtd ();
    m_sDtdText = aDtd == null ? null : aDtd.getDoctypeText ();
    _setStringText (m_sDtdText);
  }

  /**
   * @return The text of an ENTITY_REFERENCE event for a reference that was skipped: the absolute
   *         system ID of a declared external entity (as the JDK reports it), otherwise
   *         <code>null</code>
   */
  @Nullable
  private String _getSkippedEntityText (@NonNull final String sName)
  {
    final Dtd aDtd = m_aScanner.getDtd ();
    final DtdEntityDecl aDecl = aDtd == null ? null : aDtd.getGeneralEntity (sName);
    if (aDecl == null || !aDecl.isExternal ())
      return null;
    return UriHelper.resolve (aDecl.getSystemID (), aDecl.getBaseURI ());
  }

  private int _nextEvent () throws IOException, SAXException
  {
    while (true)
    {
      final int nToken;
      if (m_nPendingToken != 0)
      {
        nToken = m_nPendingToken;
        m_nPendingToken = 0;
      }
      else
        nToken = m_aScanner.next ();

      if (m_nSkipEntityDepth > 0)
      {
        // the content of an entity reported as ENTITY_REFERENCE: read, but not reported
        if (nToken == XmlScanner.START_ENTITY)
          m_nSkipEntityDepth++;
        else
          if (nToken == XmlScanner.END_ENTITY)
            m_nSkipEntityDepth--;
        continue;
      }

      switch (nToken)
      {
        case XmlScanner.START_ELEMENT:
          return START_ELEMENT;
        case XmlScanner.END_ELEMENT:
          return END_ELEMENT;
        case XmlScanner.CHARACTERS:
        {
          if (m_aScanner.isInCData ())
          {
            m_bEmptyCData = false;
            if (m_bReportCData)
            {
              _setScannerText ();
              return CDATA;
            }
          }
          final boolean bSpace = m_aScanner.isIgnorableWhitespace ();
          if (m_bCoalescing)
            _coalesce (bSpace, true);
          else
            _setScannerText ();
          return bSpace ? SPACE : CHARACTERS;
        }
        case XmlScanner.COMMENT:
          _setScannerText ();
          return COMMENT;
        case XmlScanner.PROCESSING_INSTRUCTION:
          return PROCESSING_INSTRUCTION;
        case XmlScanner.START_CDATA:
          m_bEmptyCData = true;
          continue;
        case XmlScanner.END_CDATA:
          if (m_bEmptyCData)
          {
            // an empty CDATA section is still one text event, as with the JDK; when coalescing it
            // starts a text run that the following text joins
            m_bEmptyCData = false;
            if (m_bCoalescing)
            {
              _coalesce (false, false);
              return CHARACTERS;
            }
            _setStringText ("");
            return m_bReportCData ? CDATA : CHARACTERS;
          }
          continue;
        case XmlScanner.DOCTYPE:
          _setDtd ();
          return DTD;
        case XmlScanner.START_ENTITY:
        {
          // only reported when not replacing: an internal entity becomes an ENTITY_REFERENCE whose
          // content is skipped; an external one is read and reported as if replaced (as the JDK
          // does)
          final String sName = m_aScanner.getEntityName ();
          final Dtd aDtd = m_aScanner.getDtd ();
          final DtdEntityDecl aDecl = aDtd == null ? null : aDtd.getGeneralEntity (sName);
          if (aDecl != null && aDecl.isInternal ())
          {
            m_sEntityRefName = sName;
            _setStringText (aDecl.getValueAsString ());
            m_nSkipEntityDepth = 1;
            return ENTITY_REFERENCE;
          }
          continue;
        }
        case XmlScanner.END_ENTITY:
          continue;
        case XmlScanner.SKIPPED_ENTITY:
          if (!m_bReplacing)
          {
            final String sName = m_aScanner.getEntityName ();
            m_sEntityRefName = sName;
            _setStringText (_getSkippedEntityText (sName));
            return ENTITY_REFERENCE;
          }
          continue;
        case XmlScanner.END_DOCUMENT:
          _release ();
          // After END_DOCUMENT the scanner is never used again: the getters check the event type,
          // location and namespace context check m_bReleased. So the next reader of this thread can
          // reuse it. Not after close () before the end or after an error: there the getters of the
          // last event would still read from it.
          m_aScanner.setErrorHandler (null);
          m_aScanner.setDtdListener (null);
          m_aConfig.putIdleScanner (m_aScanner);
          return END_DOCUMENT;
        default:
          throw new IllegalStateException ("Unexpected token " + nToken);
      }
    }
  }

  @NonNull
  private static String _getEventName (final int nEventType)
  {
    return nEventType > 0 && nEventType < EVENT_NAMES.length ? EVENT_NAMES[nEventType] : Integer.toString (nEventType);
  }

  @NonNull
  private IllegalStateException _wrongState (@NonNull final String sMethod, @NonNull final String sValidStates)
  {
    return new IllegalStateException ("Current state " +
                                      _getEventName (m_nEventType) +
                                      " is not among the states " +
                                      sValidStates +
                                      " valid for " +
                                      sMethod +
                                      "()");
  }

  private void _checkElement (@NonNull final String sMethod)
  {
    if (m_nEventType != START_ELEMENT && m_nEventType != END_ELEMENT)
      throw _wrongState (sMethod, "START_ELEMENT, END_ELEMENT");
  }

  private void _checkStartElement (@NonNull final String sMethod)
  {
    if (m_nEventType != START_ELEMENT && m_nEventType != ATTRIBUTE)
      throw _wrongState (sMethod, "START_ELEMENT, ATTRIBUTE");
  }

  private boolean _isAttributeIndex (final int nIndex)
  {
    return nIndex >= 0 && nIndex < m_aScanner.getAttributeCount ();
  }

  private void _checkText (@NonNull final String sMethod)
  {
    if (!hasText ())
      throw _wrongState (sMethod, "CHARACTERS, COMMENT, CDATA, SPACE, ENTITY_REFERENCE, DTD");
  }

  @Nullable
  public Object getProperty (@NonNull final String sName)
  {
    if (sName == null)
      throw new IllegalArgumentException ("The property name must not be null");

    if (PROPERTY_ENTITIES.equals (sName))
      return m_aEntities == null || m_aEntities.isEmpty () ? null : m_aEntities;
    if (PROPERTY_NOTATIONS.equals (sName))
      return m_aNotations;
    return m_aConfig.getStandardProperty (sName);
  }

  public int next () throws XMLStreamException
  {
    if (m_bFailed)
      throw new IllegalStateException ("The reader cannot go on after a fatal error");

    if (m_nEventType == END_DOCUMENT)
      throw new NoSuchElementException ("END_DOCUMENT reached: no more elements on the stream");

    if (m_bReleased)
      throw new IllegalStateException ("The reader is closed");

    try
    {
      m_nEventType = _nextEvent ();
    }
    catch (final IOException | SAXException | RuntimeException ex)
    {
      throw _fail (ex);
    }
    return m_nEventType;
  }

  public void require (final int nType, final String sNamespaceURI, final String sLocalName) throws XMLStreamException
  {
    if (nType != m_nEventType)
      throw new XMLStreamException ("Event type " +
                                    _getEventName (nType) +
                                    " specified did not match with current parser event " +
                                    _getEventName (m_nEventType),
                                    getLocation ());

    if (sNamespaceURI != null)
    {
      final String sCurrent = getNamespaceURI ();
      if (!sNamespaceURI.equals (sCurrent == null ? "" : sCurrent))
        throw new XMLStreamException ("Namespace URI '" +
                                      sNamespaceURI +
                                      "' specified did not match with current namespace URI '" +
                                      sCurrent +
                                      "'",
                                      getLocation ());
    }

    if (sLocalName != null)
    {
      if (!hasName () && m_nEventType != ENTITY_REFERENCE)
        throw new XMLStreamException ("A local name was specified, but the current event " +
                                      _getEventName (m_nEventType) +
                                      " has none",
                                      getLocation ());
      if (!sLocalName.equals (getLocalName ()))
        throw new XMLStreamException ("Local name '" +
                                      sLocalName +
                                      "' specified did not match with current local name '" +
                                      getLocalName () +
                                      "'",
                                      getLocation ());
    }
  }

  @NonNull
  public String getElementText () throws XMLStreamException
  {
    if (m_nEventType != START_ELEMENT)
      throw new XMLStreamException ("The reader must be on START_ELEMENT to read the element text", getLocation ());

    final StringBuilder aSB = new StringBuilder ();
    int nEventType = next ();
    while (nEventType != END_ELEMENT)
    {
      switch (nEventType)
      {
        case CHARACTERS:
        case CDATA:
        case SPACE:
          aSB.append (m_aText, m_nTextStart, m_nTextLen);
          break;
        case ENTITY_REFERENCE:
          if (m_sText != null)
            aSB.append (m_sText);
          break;
        case PROCESSING_INSTRUCTION:
        case COMMENT:
          break;
        case END_DOCUMENT:
          throw new XMLStreamException ("Unexpected end of the document when reading the element text", getLocation ());
        case START_ELEMENT:
          throw new XMLStreamException ("The element text must not contain an element", getLocation ());
        default:
          throw new XMLStreamException ("Unexpected event type " + _getEventName (nEventType), getLocation ());
      }
      nEventType = next ();
    }
    return aSB.toString ();
  }

  public int nextTag () throws XMLStreamException
  {
    int nEventType = next ();
    while ((nEventType == CHARACTERS && isWhiteSpace ()) ||
           (nEventType == CDATA && isWhiteSpace ()) ||
           nEventType == SPACE ||
           nEventType == PROCESSING_INSTRUCTION ||
           nEventType == COMMENT)
      nEventType = next ();

    if (nEventType != START_ELEMENT && nEventType != END_ELEMENT)
      throw new XMLStreamException ("Found " + _getEventName (nEventType) + ", expected START_ELEMENT or END_ELEMENT",
                                    getLocation ());
    return nEventType;
  }

  public boolean hasNext ()
  {
    return m_nEventType != END_DOCUMENT && !m_bReleased;
  }

  public void close ()
  {
    // the caller's streams are not closed (protected by the factory), only what the reader opened
    _release ();
  }

  @Nullable
  public String getNamespaceURI (@NonNull final String sPrefix)
  {
    if (sPrefix == null)
      throw new IllegalArgumentException ("The prefix must not be null");

    if (m_bReleased)
      return StaxNamespaceContext.EMPTY.getNamespaceURI (sPrefix);
    return StaxNamespaceContext.getNamespaceURI (m_aScanner, sPrefix);
  }

  public boolean isStartElement ()
  {
    return m_nEventType == START_ELEMENT;
  }

  public boolean isEndElement ()
  {
    return m_nEventType == END_ELEMENT;
  }

  public boolean isCharacters ()
  {
    return m_nEventType == CHARACTERS;
  }

  public boolean isWhiteSpace ()
  {
    if (m_nEventType == SPACE)
      return true;

    if (m_nEventType != CHARACTERS && m_nEventType != CDATA)
      return false;

    for (int i = 0; i < m_nTextLen; i++)
    {
      final char c = m_aText[m_nTextStart + i];
      if (c != ' ' && c != '\t' && c != '\n' && c != '\r')
        return false;
    }
    return true;
  }

  @Nullable
  public String getAttributeValue (final String sNamespaceURI, final String sLocalName)
  {
    _checkStartElement ("getAttributeValue");
    final int nCount = m_aScanner.getAttributeCount ();
    for (int i = 0; i < nCount; i++)
    {
      final XmlName aName = m_aScanner.getAttributeName (i);
      final String sName = m_bNamespaceAware ? aName.getLocalName () : aName.getQName ();
      // a null namespace URI matches any, as with the JDK; "" matches no namespace
      if (sName.equals (sLocalName) &&
          (sNamespaceURI == null || !m_bNamespaceAware || sNamespaceURI.equals (m_aScanner.getAttributeURI (i))))
        return m_aScanner.getAttributeValue (i);
    }
    return null;
  }

  public int getAttributeCount ()
  {
    _checkStartElement ("getAttributeCount");
    return m_aScanner.getAttributeCount ();
  }

  @Nullable
  public QName getAttributeName (final int nIndex)
  {
    _checkStartElement ("getAttributeName");
    if (!_isAttributeIndex (nIndex))
      return null;
    final XmlName aName = m_aScanner.getAttributeName (nIndex);
    if (!m_bNamespaceAware)
      return new QName (aName.getQName ());
    return new QName (m_aScanner.getAttributeURI (nIndex), aName.getLocalName (), aName.getPrefix ());
  }

  @Nullable
  public String getAttributeNamespace (final int nIndex)
  {
    _checkStartElement ("getAttributeNamespace");
    if (!_isAttributeIndex (nIndex))
      return null;
    final String ret = m_aScanner.getAttributeURI (nIndex);
    return ret.isEmpty () ? null : ret;
  }

  @Nullable
  public String getAttributeLocalName (final int nIndex)
  {
    _checkStartElement ("getAttributeLocalName");
    if (!_isAttributeIndex (nIndex))
      return null;
    final XmlName aName = m_aScanner.getAttributeName (nIndex);
    return m_bNamespaceAware ? aName.getLocalName () : aName.getQName ();
  }

  @Nullable
  public String getAttributePrefix (final int nIndex)
  {
    _checkStartElement ("getAttributePrefix");
    if (!_isAttributeIndex (nIndex))
      return null;
    return m_bNamespaceAware ? m_aScanner.getAttributeName (nIndex).getPrefix () : "";
  }

  @Nullable
  public String getAttributeType (final int nIndex)
  {
    _checkStartElement ("getAttributeType");
    if (!_isAttributeIndex (nIndex))
      return null;
    return m_aScanner.getAttributeType (nIndex);
  }

  @Nullable
  public String getAttributeValue (final int nIndex)
  {
    _checkStartElement ("getAttributeValue");
    if (!_isAttributeIndex (nIndex))
      return null;
    return m_aScanner.getAttributeValue (nIndex);
  }

  public boolean isAttributeSpecified (final int nIndex)
  {
    _checkStartElement ("isAttributeSpecified");
    return _isAttributeIndex (nIndex) && m_aScanner.isAttributeSpecified (nIndex);
  }

  public int getNamespaceCount ()
  {
    _checkElement ("getNamespaceCount");
    return m_bNamespaceAware ? m_aScanner.getNamespaceDeclCount () : 0;
  }

  @Nullable
  public String getNamespacePrefix (final int nIndex)
  {
    _checkElement ("getNamespacePrefix");
    if (nIndex < 0 || nIndex >= getNamespaceCount ())
      return null;
    // the default namespace has the prefix null, as the StAX javadoc says
    final String ret = m_aScanner.getNamespaceDeclPrefix (nIndex);
    return ret.isEmpty () ? null : ret;
  }

  @Nullable
  public String getNamespaceURI (final int nIndex)
  {
    _checkElement ("getNamespaceURI");
    if (nIndex < 0 || nIndex >= getNamespaceCount ())
      return null;
    // xmlns="" (undeclaring the default namespace) gives null, as with the JDK
    final String ret = m_aScanner.getNamespaceDeclURI (nIndex);
    return ret.isEmpty () ? null : ret;
  }

  @NonNull
  public NamespaceContext getNamespaceContext ()
  {
    if (m_bReleased)
      return StaxNamespaceContext.EMPTY;
    return StaxNamespaceContext.of (m_aScanner);
  }

  public int getEventType ()
  {
    return m_nEventType;
  }

  @Nullable
  public String getText ()
  {
    _checkText ("getText");
    if (m_sText == null && m_nEventType != ENTITY_REFERENCE && m_nEventType != DTD)
      m_sText = new String (m_aText, m_nTextStart, m_nTextLen);
    return m_sText;
  }

  public char @NonNull [] getTextCharacters ()
  {
    _checkText ("getTextCharacters");
    return m_aText;
  }

  public int getTextCharacters (final int nSourceStart,
                                final char @NonNull [] aTarget,
                                final int nTargetStart,
                                final int nLength) throws XMLStreamException
  {
    _checkText ("getTextCharacters");
    if (nTargetStart < 0 || nTargetStart > aTarget.length || nLength < 0 || nTargetStart + nLength > aTarget.length)
      throw new IndexOutOfBoundsException ("Invalid target range");
    if (nSourceStart < 0 || nSourceStart > m_nTextLen)
      throw new IndexOutOfBoundsException ("Invalid source start " + nSourceStart);
    final int nCopy = Math.min (nLength, m_nTextLen - nSourceStart);
    System.arraycopy (m_aText, m_nTextStart + nSourceStart, aTarget, nTargetStart, nCopy);
    return nCopy;
  }

  public int getTextStart ()
  {
    _checkText ("getTextStart");
    return m_nTextStart;
  }

  public int getTextLength ()
  {
    _checkText ("getTextLength");
    return m_nTextLen;
  }

  @Nullable
  public String getEncoding ()
  {
    return m_sEncoding;
  }

  public boolean hasText ()
  {
    return switch (m_nEventType)
    {
      case CHARACTERS, CDATA, SPACE, COMMENT, ENTITY_REFERENCE, DTD -> true;
      default -> false;
    };
  }

  @NonNull
  public Location getLocation ()
  {
    if (m_bReleased)
      return StaxLocation.UNKNOWN;
    return StaxLocation.of (m_aScanner);
  }

  @NonNull
  public QName getName ()
  {
    _checkElement ("getName");
    final XmlName aName = m_aScanner.getElementName ();
    if (!m_bNamespaceAware)
      return new QName (aName.getQName ());
    return new QName (m_aScanner.getElementURI (), aName.getLocalName (), aName.getPrefix ());
  }

  @NonNull
  public String getLocalName ()
  {
    if (m_nEventType == ENTITY_REFERENCE)
      return m_sEntityRefName;
    _checkElement ("getLocalName");
    final XmlName aName = m_aScanner.getElementName ();
    return m_bNamespaceAware ? aName.getLocalName () : aName.getQName ();
  }

  public boolean hasName ()
  {
    return m_nEventType == START_ELEMENT || m_nEventType == END_ELEMENT;
  }

  @Nullable
  public String getNamespaceURI ()
  {
    if (!hasName () || !m_bNamespaceAware)
      return null;
    final String ret = m_aScanner.getElementURI ();
    return ret.isEmpty () ? null : ret;
  }

  @Nullable
  public String getPrefix ()
  {
    if (!hasName ())
      return null;
    return m_bNamespaceAware ? m_aScanner.getElementName ().getPrefix () : "";
  }

  @Nullable
  public String getVersion ()
  {
    return m_sVersion;
  }

  public boolean isStandalone ()
  {
    return m_bStandalone;
  }

  public boolean standaloneSet ()
  {
    return m_bStandaloneSet;
  }

  @Nullable
  public String getCharacterEncodingScheme ()
  {
    return m_sDeclaredEncoding;
  }

  @NonNull
  public String getPITarget ()
  {
    if (m_nEventType != PROCESSING_INSTRUCTION)
      throw _wrongState ("getPITarget", "PROCESSING_INSTRUCTION");
    return m_aScanner.getPITarget ().getQName ();
  }

  @NonNull
  public String getPIData ()
  {
    if (m_nEventType != PROCESSING_INSTRUCTION)
      throw _wrongState ("getPIData", "PROCESSING_INSTRUCTION");
    return m_aScanner.getPIData ();
  }

  @Override
  public String toString ()
  {
    return getClass ().getSimpleName () + "[" + _getEventName (m_nEventType) + "]";
  }

  /**
   * @param nEventType
   *        A StAX event type
   * @return The name of the event type
   */
  @NonNull
  public static String getEventTypeName (final int nEventType)
  {
    return _getEventName (nEventType);
  }
}
