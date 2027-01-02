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
package com.helger.xmlparser.parser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.ext.EntityResolver2;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dtd.Dtd;
import com.helger.xmlparser.dtd.DtdAttributeDecl;
import com.helger.xmlparser.dtd.DtdContentParticle;
import com.helger.xmlparser.dtd.DtdElementDecl;
import com.helger.xmlparser.dtd.DtdEntityDecl;
import com.helger.xmlparser.dtd.DtdNotationDecl;
import com.helger.xmlparser.dtd.EDtdAttributeType;
import com.helger.xmlparser.dtd.EDtdContentType;
import com.helger.xmlparser.dtd.EDtdDefaultType;

/**
 * The DTD part of the scanner: the document type declaration with internal and external subset,
 * parameter entities, conditional sections, all markup declarations, and the validity constraints
 * that can be checked on the DTD alone. This is not performance critical code: it is written for
 * clarity and correctness.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public abstract class AbstractDtdScanner extends AbstractScannerBase
{
  /** The DTD of the current document, <code>null</code> if it has no document type declaration */
  protected Dtd m_aDtd;
  /** The receiver of DTD events, may be <code>null</code> */
  protected IDtdListener m_aDtdListener;
  /** <code>true</code> if validity constraints are reported (from the settings) */
  protected final boolean m_bValidating;

  // Set when a parameter entity was not read: later entity and attribute-list declarations are
  // not processed (XML 1.0 section 5.1)
  private boolean m_bSkipDecls;
  // depth of open INCLUDE sections
  private int m_nCondSectDepth;

  // recording of the text of the document type declaration (for the DOCTYPE text and the internal
  // subset): taken from the buffer of the document entity, from index m_nDoctypeRecFrom on
  private StringBuilder m_aDoctypeRec;
  private InputFrame m_aDoctypeRecFrame;
  private int m_nDoctypeRecFrom;

  // the notation names used in NOTATION attribute types, checked at the end of the DTD
  private final List <String []> m_aNotationRefs = new ArrayList <> ();

  /**
   * Constructor.
   *
   * @param aSettings
   *        The parser settings to use, also deciding whether validating. May not be
   *        <code>null</code>.
   * @param aSymbols
   *        The symbol table to intern names in. May not be <code>null</code>.
   */
  protected AbstractDtdScanner (@NonNull final XmlParserSettings aSettings, @NonNull final SymbolTable aSymbols)
  {
    super (aSettings, aSymbols);
    m_bValidating = aSettings.isValidating ();
  }

  /**
   * @param aListener
   *        The receiver of DTD events. May be <code>null</code>.
   */
  public void setDtdListener (@Nullable final IDtdListener aListener)
  {
    m_aDtdListener = aListener;
  }

  /**
   * @return The DTD of the document, available after the DOCTYPE token. <code>null</code> if the
   *         document has none.
   */
  @Nullable
  public Dtd getDtd ()
  {
    return m_aDtd;
  }

  /**
   * Resets the DTD related state (DTD, skipped declarations, conditional sections, internal subset
   * recording, notation references) for a new parse.
   */
  protected void resetDtdState ()
  {
    m_aDtd = null;
    m_bSkipDecls = false;
    m_nCondSectDepth = 0;
    m_aDoctypeRec = null;
    m_aDoctypeRecFrame = null;
    m_aNotationRefs.clear ();
  }

  /**
   * Reports a violated validity constraint, if validating.
   *
   * @param sMsg
   *        The message
   * @throws SAXException
   *         from the error handler
   */
  protected final void vc (@NonNull final String sMsg) throws SAXException
  {
    if (m_bValidating)
      error (sMsg);
  }

  @Override
  protected void onBeforeBufferShift (final int nKeep)
  {
    // The recorded declaration is taken from the buffer: save the part that fill () is about to
    // drop, the rest is appended at the closing '>'
    if (m_aDoctypeRec != null && m_aFrame == m_aDoctypeRecFrame)
    {
      if (nKeep > m_nDoctypeRecFrom)
        m_aDoctypeRec.append (m_aBuf, m_nDoctypeRecFrom, nKeep - m_nDoctypeRecFrom);
      m_nDoctypeRecFrom = 0;
    }
  }

  private boolean _isInExternalSubset ()
  {
    return m_aFrame.m_bInExternalSubset;
  }

  // a declaration is "external" if it is in the external subset or in a parameter entity
  private boolean _isExternalDecl ()
  {
    for (InputFrame aFrame = m_aFrame; aFrame != null; aFrame = aFrame.m_aParent)
      if (aFrame.m_bInExternalSubset || (aFrame.m_aEntity != null && aFrame.m_aEntity.isParameter ()))
        return true;
    return false;
  }

  /**
   * Pushes the frame of a parameter entity.
   *
   * @param aName
   *        The entity name
   * @param bBetweenDecls
   *        <code>true</code> if referenced between declarations
   * @param bInLiteral
   *        <code>true</code> if referenced inside an entity value
   * @return <code>true</code> if pushed, <code>false</code> if the entity was not read
   */
  private boolean _pushParameterEntity (@NonNull final XmlName aName,
                                        final boolean bBetweenDecls,
                                        final boolean bInLiteral) throws IOException, SAXException
  {
    // After any parameter entity reference, an undeclared general entity is only a validity error
    // (WFC: Entity Declared)
    m_aDtd.setHasExternalParts (true);
    final String sName = aName.getQName ();
    final DtdEntityDecl aEntity = m_aDtd.getParameterEntity (sName);
    if (aEntity == null)
    {
      // A declaration may have been in an entity that was not read, so this is fatal only with
      // standalone="yes"; the declarations after it must not be processed (section 5.1)
      if (m_nStandalone == 1)
        throw fatal ("The parameter entity '%" + sName + ";' was referenced, but not declared");
      vc ("The parameter entity '%" + sName + ";' was referenced, but not declared");
      m_bSkipDecls = true;
      return false;
    }

    if (aEntity.isInUse ())
      throw fatal ("Recursive reference to parameter entity '%" + sName + ";'");

    final InputFrame aFrame;
    if (aEntity.isInternal ())
    {
      countExpansion (aEntity, aEntity.getValue ().length);
      aFrame = createInternalFrame (aEntity, "%" + sName);
    }
    else
    {
      if (!m_aSettings.isProcessDtd () || (!m_bValidating && !m_aSettings.isExternalParameterEntities ()))
      {
        m_bSkipDecls = true;
        return false;
      }
      countExpansion (aEntity, 0);
      aFrame = openExternal ("%" + sName, aEntity.getPublicID (), aEntity.getSystemID (), aEntity.getBaseURI ());
      aFrame.m_aEntity = aEntity;
      aFrame.m_sReportName = "%" + sName;
    }

    // The restrictions of the internal subset (WFC: PEs in Internal Subset) do not apply inside
    // external parameter entities
    aFrame.m_bInExternalSubset = m_aFrame.m_bInExternalSubset || aEntity.isExternal ();
    aFrame.m_bBetweenDecls = bBetweenDecls;
    pushFrame (aFrame);
    if (aEntity.isExternal ())
      scanXmlDeclIfPresent (true, aFrame);
    if (m_aSettings.isReportEntityBoundaries () && m_aDtdListener != null && !bInLiteral)
    {
      aFrame.m_bReported = true;
      m_aDtdListener.startEntity ("%" + sName);
    }
    return true;
  }

  private void _popParameterEntity () throws IOException, SAXException
  {
    final InputFrame aFrame = m_aFrame;
    popFrame ();
    if (aFrame.m_bReported)
      m_aDtdListener.endEntity (aFrame.m_sReportName);
  }

  /**
   * Skips white space inside a markup declaration. Parameter entity references are expanded (only
   * allowed in the external subset) and the boundaries of parameter entities count as white space.
   *
   * @return <code>true</code> if white space (or an entity boundary) was skipped
   */
  private boolean _skipDeclWS () throws IOException, SAXException
  {
    boolean bSkipped = false;
    while (true)
    {
      if (skipWS ())
        bSkipped = true;
      final int c = peek ();
      if (c < 0)
      {
        // The end of a parameter entity counts as white space: the replacement text is included
        // with a leading and trailing space (XML 1.0 section 4.4.8)
        if (m_aFrame.m_aEntity != null && m_aFrame.m_aEntity.isParameter ())
        {
          _popParameterEntity ();
          bSkipped = true;
          continue;
        }
        return bSkipped;
      }
      if (c == '%')
      {
        if (!ensure (2))
          return bSkipped;
        final char c2 = m_aBuf[m_nPos + 1];
        // Only '%' followed by a name is a reference; '%' and white space starts a parameter entity
        // declaration
        if (!(c2 < 0x80 ? NAME_START_ASCII[c2]
                        : XmlChars.isNCNameStartChar (c2, m_eNameRules) ||
                          (Character.isHighSurrogate (c2) && m_eNameRules.isSupplementaryNameCharAllowed ())))
          return bSkipped;
        if (!_isInExternalSubset ())
          throw fatal ("Parameter entity references are not allowed within markup declarations in the internal subset");
        m_nPos++;
        final XmlName aName = requireName ("in parameter entity reference");
        if (read () != ';')
          throw fatal ("The parameter entity reference '%" + aName + "' must end with ';'");
        _pushParameterEntity (aName, false, false);
        bSkipped = true;
        continue;
      }
      return bSkipped;
    }
  }

  private void _requireDeclWS (@NonNull final String sContext) throws IOException, SAXException
  {
    if (!_skipDeclWS ())
      throw fatal ("White space is required " + sContext + " but found " + charDesc (peek ()));
  }

  /**
   * Checks the end of a declaration: the '>' must be in the same entity as the start.
   */
  private void _endDecl (@NonNull final InputFrame aStartFrame,
                         @NonNull final String sWhat) throws IOException, SAXException
  {
    _skipDeclWS ();
    if (read () != '>')
      throw fatal ("The " + sWhat + " must end with '>'");
    if (m_aFrame != aStartFrame)
    {
      // Crossing an entity boundary is a well-formedness error in the internal subset and for a
      // parameter entity referenced between declarations (production [28a] DeclSep), elsewhere
      // only a validity error
      if (!aStartFrame.m_bInExternalSubset && !m_aFrame.m_bInExternalSubset)
        throw fatal ("The " + sWhat + " is not completely contained in the same parameter entity");
      if (aStartFrame.m_bBetweenDecls || m_aFrame.m_bBetweenDecls)
        throw fatal ("The " + sWhat + " is not completely contained in the same parameter entity");
      vc ("The " + sWhat + " is not completely contained in the same parameter entity (Proper Declaration/PE Nesting)");
    }
  }

  private void _scanExternalSubset (@NonNull final InputFrame aFrame) throws IOException, SAXException
  {
    aFrame.m_bInExternalSubset = true;
    aFrame.m_sReportName = "[dtd]";
    pushFrame (aFrame);
    scanXmlDeclIfPresent (true, aFrame);
    if (m_aSettings.isReportEntityBoundaries () && m_aDtdListener != null)
    {
      aFrame.m_bReported = true;
      m_aDtdListener.startEntity ("[dtd]");
    }
    _scanDeclarations (true);
    final boolean bReported = aFrame.m_bReported;
    popFrame ();
    if (bReported)
      m_aDtdListener.endEntity ("[dtd]");
  }

  /**
   * @return The external subset an {@link EntityResolver2} provides for the root element
   *         ({@link EntityResolver2#getExternalSubset}), or <code>null</code> if there is no such
   *         resolver, it provides nothing, or external DTDs are not loaded.
   */
  @Nullable
  private InputSource _getExternalSubsetFromResolver (@NonNull final XmlName aRootName) throws IOException, SAXException
  {
    if (!m_bValidating && !m_aSettings.isLoadExternalDtd ())
      return null;
    if (!(m_aSettings.getEntityResolver () instanceof final EntityResolver2 aResolver2))
      return null;
    return aResolver2.getExternalSubset (aRootName.getQName (), getCurrentBaseURI ());
  }

  /**
   * Scans the document type declaration after <code>&lt;!DOCTYPE</code>, including both subsets.
   *
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on a fatal error (also if DOCTYPE is disallowed) or if the error handler throws
   */
  protected final void scanDoctypeDecl () throws IOException, SAXException
  {
    if (m_aSettings.isDisallowDoctype ())
      throw fatal ("DOCTYPE is disallowed when the feature \"http://apache.org/xml/features/disallow-doctype-decl\" set to true");
    final boolean bKeepSubset = m_aSettings.isKeepInternalSubset ();
    if (bKeepSubset || m_aSettings.isKeepDoctypeText ())
    {
      // the caller has already consumed "<!DOCTYPE" from the buffer of the document entity
      m_aDoctypeRec = new StringBuilder ("<!DOCTYPE");
      m_aDoctypeRecFrame = m_aFrame;
      m_nDoctypeRecFrom = m_nPos;
    }
    if (!skipWS ())
      throw fatal ("White space is required after '<!DOCTYPE'");
    final XmlName aName = requireName ("as root element type in the document type declaration");
    m_aDtd = new Dtd (aName);
    final boolean bWS = skipWS ();
    String sPublicID = null;
    String sSystemID = null;
    if (lookingAt ("SYSTEM") || lookingAt ("PUBLIC"))
    {
      if (!bWS)
        throw fatal ("White space is required before the external ID in the document type declaration");
      final String [] aIDs = _scanExternalID (false);
      sPublicID = aIDs[0];
      sSystemID = aIDs[1];
      skipWS ();
      m_aDtd.setHasExternalParts (true);
    }
    m_aDtd.setPublicID (sPublicID);
    m_aDtd.setSystemID (sSystemID);
    if (m_aDtdListener != null)
      m_aDtdListener.startDTD (aName.getQName (), sPublicID, sSystemID);

    // the internal subset within the recorded text; the indices are relative to the recording
    int nSubsetStart = -1;
    int nSubsetEnd = -1;
    if (peek () == '[')
    {
      m_nPos++;
      if (m_aDoctypeRec != null)
        nSubsetStart = m_aDoctypeRec.length () + m_nPos - m_nDoctypeRecFrom;
      _scanDeclarations (false);
      // at ']'
      if (m_aDoctypeRec != null)
        nSubsetEnd = m_aDoctypeRec.length () + m_nPos - m_nDoctypeRecFrom;
      m_nPos++;
      skipWS ();
    }
    if (read () != '>')
      throw fatal ("The document type declaration must end with '>'");
    if (m_aDoctypeRec != null)
    {
      m_aDoctypeRec.append (m_aBuf, m_nDoctypeRecFrom, m_nPos - m_nDoctypeRecFrom);
      final String sText = m_aDoctypeRec.toString ();
      if (m_aSettings.isKeepDoctypeText ())
        m_aDtd.setDoctypeText (sText);
      if (bKeepSubset && nSubsetStart >= 0)
        m_aDtd.setInternalSubset (sText.substring (nSubsetStart, nSubsetEnd));
      m_aDoctypeRec = null;
      m_aDoctypeRecFrame = null;
    }

    if (!m_aSettings.isProcessDtd ())
    {
      // only checked for well-formedness: the document goes on without any declaration, and as the
      // DTD then has no external parts, a reference to an undeclared entity is a fatal error
      final Dtd aEmpty = new Dtd (aName);
      aEmpty.setPublicID (sPublicID);
      aEmpty.setSystemID (sSystemID);
      aEmpty.setInternalSubset (m_aDtd.getInternalSubset ());
      aEmpty.setDoctypeText (m_aDtd.getDoctypeText ());
      m_aDtd = aEmpty;
    }
    else
    {
      // The external subset is read after the internal one, so that the internal declarations take
      // precedence (first declaration wins)
      if (sSystemID != null && (m_bValidating || m_aSettings.isLoadExternalDtd ()))
        _scanExternalSubset (openExternal ("[dtd]", sPublicID, sSystemID, getCurrentBaseURI ()));
      else
        if (sSystemID == null)
        {
          final InputSource aSrc = _getExternalSubsetFromResolver (aName);
          if (aSrc != null)
          {
            m_aDtd.setHasExternalParts (true);
            _scanExternalSubset (openInputSource (aSrc, getCurrentBaseURI (), false));
          }
        }
    }
    if (m_bValidating)
      _checkDtdAtEnd ();
    if (m_aDtdListener != null)
      m_aDtdListener.endDTD ();
  }

  private void _checkDtdAtEnd () throws SAXException
  {
    // Checked only now because notations and element types may be declared after their use
    for (final String [] aRef : m_aNotationRefs)
      if (m_aDtd.getNotation (aRef[0]) == null)
        error ("The notation '" + aRef[0] + "' used in " + aRef[1] + " is not declared");
    for (final DtdEntityDecl aEntity : m_aDtd.getGeneralEntities ())
      if (aEntity.isUnparsed () && m_aDtd.getNotation (aEntity.getNotation ()) == null)
        error ("The notation '" +
               aEntity.getNotation () +
               "' of the unparsed entity '" +
               aEntity.getName () +
               "' is not declared");
    for (final DtdElementDecl aElement : m_aDtd.getElements ().values ())
      if (aElement.getNotationAttribute () != null && aElement.getContentType () == EDtdContentType.EMPTY)
        error ("The NOTATION attribute '" +
               aElement.getNotationAttribute ().getName () +
               "' must not be declared for the EMPTY element type '" +
               aElement.getName () +
               "'");
  }

  /**
   * For a document without document type declaration: asks an {@link EntityResolver2} for an
   * external subset when the root element is found ({@link EntityResolver2#getExternalSubset}) and
   * reads it as if the document had a document type declaration with this external subset. Does
   * nothing without such a resolver, if the resolver provides nothing, or if external DTDs are not
   * loaded.
   *
   * @param aRootName
   *        The name of the root element. May not be <code>null</code>.
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on a fatal error in the external subset or if a handler throws
   */
  protected final void scanExternalSubsetWithoutDoctype (@NonNull final XmlName aRootName) throws IOException, SAXException
  {
    final InputSource aSrc = _getExternalSubsetFromResolver (aRootName);
    if (aSrc == null)
      return;
    m_aDtd = new Dtd (aRootName);
    m_aDtd.setPublicID (aSrc.getPublicId ());
    m_aDtd.setSystemID (aSrc.getSystemId ());
    m_aDtd.setHasExternalParts (true);
    if (m_aDtdListener != null)
      m_aDtdListener.startDTD (aRootName.getQName (), aSrc.getPublicId (), aSrc.getSystemId ());
    _scanExternalSubset (openInputSource (aSrc, getCurrentBaseURI (), false));
    if (m_bValidating)
      _checkDtdAtEnd ();
    if (m_aDtdListener != null)
      m_aDtdListener.endDTD ();
  }

  /**
   * Scans an external ID (or a public ID only, for notations).
   *
   * @param bAllowPublicOnly
   *        <code>true</code> in notation declarations
   * @return [publicID, systemID]
   */
  private String @NonNull [] _scanExternalID (final boolean bAllowPublicOnly) throws IOException, SAXException
  {
    final String [] ret = new String [2];
    if (skipString ("SYSTEM"))
    {
      _requireDeclWS ("after 'SYSTEM'");
      ret[1] = scanSystemLiteral ();
    }
    else
      if (skipString ("PUBLIC"))
      {
        _requireDeclWS ("after 'PUBLIC'");
        ret[0] = scanPubidLiteral ();
        final boolean bWS = _skipDeclWS ();
        final int c = peek ();
        if (c == '"' || c == '\'')
        {
          if (!bWS)
            throw fatal ("White space is required between the public ID and the system ID");
          ret[1] = scanSystemLiteral ();
        }
        else
          if (!bAllowPublicOnly)
            throw fatal ("The system ID is required after the public ID");
      }
      else
        throw fatal ("'SYSTEM' or 'PUBLIC' expected");
    return ret;
  }

  /**
   * Scans markup declarations and declaration separators until the end of the internal subset (at
   * ']', not consumed) or of the external subset.
   *
   * @param bExternal
   *        <code>true</code> for the external subset
   */
  private void _scanDeclarations (final boolean bExternal) throws IOException, SAXException
  {
    final InputFrame aSubsetFrame = m_aFrame;
    while (true)
    {
      skipWS ();
      int c = peek ();
      if (c < 0)
      {
        if (m_aFrame != aSubsetFrame)
        {
          // end of a parameter entity between declarations
          _popParameterEntity ();
          continue;
        }
        if (m_nCondSectDepth > 0)
          throw fatal ("Unterminated conditional section");
        if (!bExternal)
          throw fatal ("The internal subset of the document type declaration is not terminated");
        return;
      }
      if (c == '%')
      {
        m_nPos++;
        final XmlName aName = requireName ("in parameter entity reference");
        if (read () != ';')
          throw fatal ("The parameter entity reference '%" + aName + "' must end with ';'");
        _pushParameterEntity (aName, true, false);
        continue;
      }
      if (c == ']')
      {
        if (!bExternal && m_aFrame == aSubsetFrame)
        {
          if (m_nCondSectDepth > 0)
            throw fatal ("Unterminated conditional section");
          return;
        }
        if (m_nCondSectDepth > 0 && lookingAt ("]]>"))
        {
          m_nPos += 3;
          m_nCondSectDepth--;
          continue;
        }
        throw fatal ("Unexpected ']' in the DTD");
      }
      if (c != '<')
        throw fatal ("A markup declaration is expected in the DTD but found " + charDesc (c));
      if (!ensure (2))
        throw fatal ("Incomplete markup declaration");
      c = m_aBuf[m_nPos + 1];
      if (c == '?')
      {
        m_nPos += 2;
        final XmlName aTarget = scanPI ();
        if (m_aDtdListener != null)
          m_aDtdListener.processingInstruction (aTarget.getQName (), tokString ());
        continue;
      }
      if (c != '!')
        throw fatal ("A markup declaration is expected in the DTD");
      final InputFrame aStartFrame = m_aFrame;
      if (skipString ("<!--"))
      {
        scanCommentBody ();
        if (m_aDtdListener != null)
          m_aDtdListener.comment (m_aTok, 0, m_nTokLen);
      }
      else
        if (skipString ("<!ELEMENT"))
          _scanElementDecl (aStartFrame);
        else
          if (skipString ("<!ATTLIST"))
            _scanAttlistDecl (aStartFrame);
          else
            if (skipString ("<!ENTITY"))
              _scanEntityDecl (aStartFrame);
            else
              if (skipString ("<!NOTATION"))
                _scanNotationDecl (aStartFrame);
              else
                if (skipString ("<!["))
                  _scanConditionalSection (aStartFrame);
                else
                  throw fatal ("A markup declaration is expected in the DTD");
    }
  }

  private void _scanConditionalSection (@NonNull final InputFrame aStartFrame) throws IOException, SAXException
  {
    if (!_isInExternalSubset ())
      throw fatal ("Conditional sections are only allowed in the external subset");
    _skipDeclWS ();
    final boolean bInclude;
    if (skipString ("INCLUDE"))
      bInclude = true;
    else
      if (skipString ("IGNORE"))
        bInclude = false;
      else
        throw fatal ("'INCLUDE' or 'IGNORE' expected in a conditional section");
    _skipDeclWS ();
    if (read () != '[')
      throw fatal ("'[' expected in a conditional section");
    if (m_aFrame != aStartFrame)
      vc ("The conditional section start is not in the same parameter entity (Proper Conditional Section/PE Nesting)");
    if (bInclude)
    {
      m_nCondSectDepth++;
      return;
    }
    // skip the ignored content, nested sections included; parameter entity references are not
    // recognised in it (XML 1.0 section 3.4)
    int nDepth = 1;
    while (nDepth > 0)
    {
      final int c = readCheckedCodePoint ();
      if (c < 0)
        throw fatal ("Unterminated IGNORE section");
      if (c == '<' && skipString ("!["))
        nDepth++;
      else
        if (c == ']' && skipString ("]>"))
          nDepth--;
    }
  }

  private void _scanElementDecl (@NonNull final InputFrame aStartFrame) throws IOException, SAXException
  {
    _requireDeclWS ("after '<!ELEMENT'");
    final XmlName aName = requireName ("in the element type declaration");
    _requireDeclWS ("after the element type name");
    final DtdElementDecl aDecl = m_aDtd.getOrCreateElement (aName);
    final boolean bDuplicate = aDecl.isDeclared ();
    // A duplicate is still scanned for syntax, but the first declaration stays in effect
    if (bDuplicate)
      vc ("The element type '" + aName + "' is declared more than once (Unique Element Type Declaration)");
    final boolean bExternal = _isExternalDecl ();
    final String sModel;
    if (skipString ("EMPTY"))
    {
      sModel = "EMPTY";
      if (!bDuplicate)
        aDecl.setDeclaration (EDtdContentType.EMPTY, null, null, sModel, bExternal);
    }
    else
      if (skipString ("ANY"))
      {
        sModel = "ANY";
        if (!bDuplicate)
          aDecl.setDeclaration (EDtdContentType.ANY, null, null, sModel, bExternal);
      }
      else
      {
        if (peek () != '(')
          throw fatal ("The content model of element type '" + aName + "' must start with '(', 'EMPTY' or 'ANY'");
        final InputFrame aGroupFrame = m_aFrame;
        m_nPos++;
        _skipDeclWS ();
        if (skipString ("#PCDATA"))
        {
          // Mixed content
          final List <XmlName> aNames = new ArrayList <> ();
          final StringBuilder aSB = new StringBuilder ("(#PCDATA");
          while (true)
          {
            _skipDeclWS ();
            final int c = read ();
            if (c == ')')
            {
              if (m_aFrame != aGroupFrame)
                vc ("The group of element type '" +
                    aName +
                    "' is not properly nested in parameter entities (Proper Group/PE Nesting)");
              aSB.append (')');
              if (peek () == '*')
              {
                m_nPos++;
                aSB.append ('*');
              }
              else
                if (!aNames.isEmpty ())
                  throw fatal ("Mixed content with element types must end with ')*'");
              break;
            }
            if (c != '|')
              throw fatal ("'|' or ')' expected in the mixed content model of element type '" + aName + "'");
            _skipDeclWS ();
            final XmlName aChild = requireName ("in the mixed content model");
            if (aNames.contains (aChild))
              vc ("The element type '" +
                  aChild +
                  "' occurs more than once in the mixed content model of '" +
                  aName +
                  "'");
            aNames.add (aChild);
            aSB.append ('|').append (aChild.getQName ());
          }
          sModel = aSB.toString ();
          if (!bDuplicate)
            aDecl.setDeclaration (EDtdContentType.MIXED, null, aNames, sModel, bExternal);
        }
        else
        {
          final DtdContentParticle aCP = _scanChildrenGroup (aName, aGroupFrame);
          sModel = aCP.toString ();
          if (!bDuplicate)
            aDecl.setDeclaration (EDtdContentType.CHILDREN, aCP, null, sModel, bExternal);
        }
      }
    _endDecl (aStartFrame, "element type declaration");
    if (!bDuplicate && m_aDtdListener != null)
      m_aDtdListener.elementDecl (aName.getQName (), sModel);
  }

  private char _scanOccurrence () throws IOException, SAXException
  {
    final int c = peek ();
    if (c == '?' || c == '*' || c == '+')
    {
      m_nPos++;
      return (char) c;
    }
    return 0;
  }

  /**
   * Scans a choice or sequence after its '('.
   */
  @NonNull
  private DtdContentParticle _scanChildrenGroup (@NonNull final XmlName aElement,
                                                 @NonNull final InputFrame aGroupFrame) throws IOException, SAXException
  {
    final List <DtdContentParticle> aItems = new ArrayList <> ();
    int nSep = 0;
    while (true)
    {
      _skipDeclWS ();
      final DtdContentParticle aItem;
      if (peek () == '(')
      {
        final InputFrame aInnerFrame = m_aFrame;
        m_nPos++;
        aItem = _scanChildrenGroup (aElement, aInnerFrame);
      }
      else
      {
        if (lookingAt ("#PCDATA"))
          throw fatal ("'#PCDATA' must come first in a mixed content model");
        aItem = new DtdContentParticle (DtdContentParticle.KIND_NAME,
                                        requireName ("in the content model of '" + aElement + "'"));
        aItem.setOccurrence (_scanOccurrence ());
      }
      aItems.add (aItem);
      _skipDeclWS ();
      final int c = read ();
      if (c == ')')
      {
        if (m_aFrame != aGroupFrame)
          vc ("The group in the content model of '" +
              aElement +
              "' is not properly nested in parameter entities (Proper Group/PE Nesting)");
        break;
      }
      if (c != ',' && c != '|')
        throw fatal ("',', '|' or ')' expected in the content model of element type '" +
                     aElement +
                     "' but found " +
                     charDesc (c));
      if (nSep != 0 && nSep != c)
        throw fatal ("',' and '|' must not be mixed in one group of the content model of element type '" +
                     aElement +
                     "'");
      nSep = c;
    }
    final DtdContentParticle ret = new DtdContentParticle (nSep == '|' ? DtdContentParticle.KIND_CHOICE
                                                                       : DtdContentParticle.KIND_SEQ, null);
    for (final DtdContentParticle aItem : aItems)
      ret.addChild (aItem);
    ret.setOccurrence (_scanOccurrence ());
    return ret;
  }

  private void _scanAttlistDecl (@NonNull final InputFrame aStartFrame) throws IOException, SAXException
  {
    _requireDeclWS ("after '<!ATTLIST'");
    final XmlName aElementName = requireName ("in the attribute-list declaration");
    // After an unread parameter entity the declaration is only checked for syntax (section 5.1)
    final DtdElementDecl aElement = m_bSkipDecls ? null : m_aDtd.getOrCreateElement (aElementName);
    final boolean bExternal = _isExternalDecl ();
    while (true)
    {
      final boolean bWS = _skipDeclWS ();
      final int c0 = peek ();
      if (c0 == '>')
        break;
      if (!bWS)
        throw fatal ("White space is required before the attribute name in the attribute-list declaration of '" +
                     aElementName +
                     "'");
      final XmlName aAttrName = requireName ("as attribute name in the attribute-list declaration");
      _requireDeclWS ("after the attribute name '" + aAttrName + "'");
      // type
      EDtdAttributeType eType;
      String [] aEnum = null;
      if (peek () == '(')
      {
        eType = EDtdAttributeType.ENUMERATION;
        aEnum = _scanEnumeration (false, aAttrName);
      }
      else
      {
        final XmlName aType = requireName ("as attribute type");
        switch (aType.getQName ())
        {
          case "CDATA":
            eType = EDtdAttributeType.CDATA;
            break;
          case "ID":
            eType = EDtdAttributeType.ID;
            break;
          case "IDREF":
            eType = EDtdAttributeType.IDREF;
            break;
          case "IDREFS":
            eType = EDtdAttributeType.IDREFS;
            break;
          case "ENTITY":
            eType = EDtdAttributeType.ENTITY;
            break;
          case "ENTITIES":
            eType = EDtdAttributeType.ENTITIES;
            break;
          case "NMTOKEN":
            eType = EDtdAttributeType.NMTOKEN;
            break;
          case "NMTOKENS":
            eType = EDtdAttributeType.NMTOKENS;
            break;
          case "NOTATION":
            eType = EDtdAttributeType.NOTATION;
            _requireDeclWS ("after 'NOTATION'");
            if (peek () != '(')
              throw fatal ("'(' expected after 'NOTATION'");
            aEnum = _scanEnumeration (true, aAttrName);
            break;
          default:
            throw fatal ("Invalid attribute type '" + aType + "'");
        }
      }
      _requireDeclWS ("after the attribute type of '" + aAttrName + "'");
      // default
      final EDtdDefaultType eDefault;
      String sDefault = null;
      if (skipString ("#REQUIRED"))
        eDefault = EDtdDefaultType.REQUIRED;
      else
        if (skipString ("#IMPLIED"))
          eDefault = EDtdDefaultType.IMPLIED;
        else
        {
          if (skipString ("#FIXED"))
          {
            eDefault = EDtdDefaultType.FIXED;
            _requireDeclWS ("after '#FIXED'");
          }
          else
          {
            if (peek () == '#')
              throw fatal ("'#REQUIRED', '#IMPLIED' or '#FIXED' expected");
            eDefault = EDtdDefaultType.DEFAULT;
          }
          sDefault = _scanDefaultAttValue (eType);
        }
      if (aElement != null)
      {
        final DtdAttributeDecl aDecl = new DtdAttributeDecl (aElementName,
                                                             aAttrName,
                                                             eType,
                                                             aEnum,
                                                             eDefault,
                                                             sDefault,
                                                             bExternal);
        if (aElement.addAttribute (aDecl))
        {
          if (eType == EDtdAttributeType.ID)
          {
            if (aElement.getIDAttribute () != null)
              vc ("The element type '" + aElementName + "' has more than one ID attribute (One ID per Element Type)");
            else
              aElement.setIDAttribute (aDecl);
            if (eDefault != EDtdDefaultType.IMPLIED && eDefault != EDtdDefaultType.REQUIRED)
              vc ("The ID attribute '" +
                  aAttrName +
                  "' must have a declared default of #IMPLIED or #REQUIRED (ID Attribute Default)");
          }
          else
            if (eType == EDtdAttributeType.NOTATION)
            {
              if (aElement.getNotationAttribute () != null)
                vc ("The element type '" +
                    aElementName +
                    "' has more than one NOTATION attribute (One Notation Per Element Type)");
              else
                aElement.setNotationAttribute (aDecl);
              for (final String sNotation : aEnum)
                m_aNotationRefs.add (new String [] { sNotation, "attribute '" + aAttrName + "'" });
            }
          if (sDefault != null && m_bValidating)
            _checkDefaultValue (aDecl);
          if (m_aDtdListener != null)
            m_aDtdListener.attributeDecl (aElementName.getQName (),
                                          aAttrName.getQName (),
                                          aDecl.getTypeString (),
                                          aDecl.getModeString (),
                                          sDefault);
        }
        else
          // The first declaration is binding; a warning is allowed at user option (section 3.3)
          warning ("Attribute '" + aAttrName + "' of element type '" + aElementName + "' is declared more than once");
      }
    }
    _endDecl (aStartFrame, "attribute-list declaration");
  }

  private void _checkDefaultValue (@NonNull final DtdAttributeDecl aDecl) throws SAXException
  {
    final String sValue = aDecl.getDefaultValue ();
    final String sWhat = "The default value '" + sValue + "' of attribute '" + aDecl.getName () + "'";
    switch (aDecl.getType ())
    {
      case ID:
      case IDREF:
      case ENTITY:
        if (!XmlChars.isName (sValue, m_eNameRules))
          error (sWhat + " is not a valid name (Attribute Default Value Syntactically Correct)");
        break;
      case IDREFS:
      case ENTITIES:
        // The value of a tokenized type is already normalised to single spaces
        for (final String s : StringSplitHelper.getExploded (' ', sValue))
          if (!XmlChars.isName (s, m_eNameRules))
            error (sWhat + " is not a list of names (Attribute Default Value Syntactically Correct)");
        break;
      case NMTOKEN:
        if (!XmlChars.isNmtoken (sValue, m_eNameRules))
          error (sWhat + " is not a valid name token (Attribute Default Value Syntactically Correct)");
        break;
      case NMTOKENS:
        for (final String s : StringSplitHelper.getExploded (' ', sValue))
          if (!XmlChars.isNmtoken (s, m_eNameRules))
            error (sWhat + " is not a list of name tokens (Attribute Default Value Syntactically Correct)");
        break;
      case NOTATION:
      case ENUMERATION:
      {
        boolean bFound = false;
        for (final String s : aDecl.getEnumeration ())
          if (s.equals (sValue))
            bFound = true;
        if (!bFound)
          error (sWhat + " is not one of the enumerated values (Attribute Default Value Syntactically Correct)");
        break;
      }
      default:
        break;
    }
  }

  private String @NonNull [] _scanEnumeration (final boolean bNotation,
                                               @NonNull final XmlName aAttrName) throws IOException, SAXException
  {
    // at '('
    final InputFrame aGroupFrame = m_aFrame;
    m_nPos++;
    final List <String> aValues = new ArrayList <> ();
    while (true)
    {
      _skipDeclWS ();
      final XmlName aValue = bNotation ? requireName ("as notation name") : scanNameSlow (true);
      if (aValue == null)
        throw fatal ("A name token is expected in the enumeration of attribute '" + aAttrName + "'");
      if (aValues.contains (aValue.getQName ()))
        vc ("The value '" +
            aValue +
            "' occurs more than once in the enumeration of attribute '" +
            aAttrName +
            "' (No Duplicate Tokens)");
      aValues.add (aValue.getQName ());
      _skipDeclWS ();
      final int c = read ();
      if (c == ')')
        break;
      if (c != '|')
        throw fatal ("'|' or ')' expected in the enumeration of attribute '" + aAttrName + "'");
    }
    if (m_aFrame != aGroupFrame)
      vc ("The enumeration of attribute '" + aAttrName + "' is not properly nested in parameter entities");
    return aValues.toArray (new String [0]);
  }

  /**
   * Parses a character reference within an array, starting at the '&amp;'.
   *
   * @return [code point, index after ';']
   */
  private int @NonNull [] _parseCharRefInArray (final char @NonNull [] aValue, final int nStart) throws SAXException
  {
    // Character references were expanded when the entity value was scanned: one left in the
    // replacement text was written escaped in the literal, e.g. "&#38;#60;"
    int i = nStart + 2;
    int nValue = 0;
    boolean bAny = false;
    final boolean bHex = i < aValue.length && aValue[i] == 'x';
    if (bHex)
      i++;
    while (i < aValue.length && aValue[i] != ';')
    {
      final int nDigit = Character.digit (aValue[i], bHex ? 16 : 10);
      if (aValue[i] >= 0x80 || nDigit < 0)
        throw fatal ("Invalid character reference in entity replacement text");
      nValue = Math.min (nValue * (bHex ? 16 : 10) + nDigit, 0x110000);
      bAny = true;
      i++;
    }
    if (!bAny || i >= aValue.length)
      throw fatal ("Invalid character reference in entity replacement text");
    if (!isCharRefValue (nValue))
      throw fatal ("The character reference refers to an invalid XML character");
    return new int [] { nValue, i + 1 };
  }

  /**
   * Resolves a general entity referenced in an attribute value (WFC Entity Declared, No External
   * Entity References).
   *
   * @param aName
   *        The name (not a predefined one)
   * @return The entity or <code>null</code> if it is undeclared and that is only a validity error
   * @throws SAXException
   *         if the entity is undeclared (and that is a well-formedness error) or external, or if
   *         the error handler throws
   */
  @Nullable
  protected final DtdEntityDecl resolveEntityInAttrValue (@NonNull final XmlName aName) throws SAXException
  {
    final DtdEntityDecl aEntity = m_aDtd == null ? null : m_aDtd.getGeneralEntity (aName.getQName ());
    // With standalone="yes" only declarations outside the external subset and parameter entities
    // count (WFC: Entity Declared); without external parts every declaration was read, so an
    // undeclared entity is fatal too
    if (aEntity == null || (m_nStandalone == 1 && aEntity.isExternalDecl ()))
    {
      final String sMsg = "The entity '" + aName + "' was referenced, but not declared";
      if (m_aDtd == null || !m_aDtd.hasExternalParts () || m_nStandalone == 1)
        throw fatal (sMsg);
      vc (sMsg);
      return null;
    }
    if (aEntity.isExternal ())
      throw fatal ("The external entity reference '&" + aName + ";' is not permitted in an attribute value");
    return aEntity;
  }

  /**
   * Appends the normalised replacement text of an internal entity to an attribute value: white
   * space becomes a space, references are expanded recursively.
   *
   * @param aEntity
   *        The internal entity
   * @param aTarget
   *        The value buffer
   * @throws SAXException
   *         on a recursive reference, a '&lt;' or an invalid reference in the replacement text, an
   *         exceeded entity limit, or if the error handler throws
   */
  protected final void appendEntityToAttrValue (@NonNull final DtdEntityDecl aEntity,
                                                @NonNull final TextBuffer aTarget) throws SAXException
  {
    if (aEntity.isInUse ())
      throw fatal ("Recursive reference to entity '" + aEntity.getName () + "'");
    final char [] aValue = aEntity.getValue ();
    countExpansion (aEntity, aValue.length);
    aEntity.setInUse (true);
    try
    {
      int i = 0;
      while (i < aValue.length)
      {
        final char c = aValue[i];
        if (c == '<')
          throw fatal ("The replacement text of entity '" +
                       aEntity.getName () +
                       "' must not contain '<' when referenced in an attribute value");
        if (c == '&')
        {
          if (i + 1 < aValue.length && aValue[i + 1] == '#')
          {
            final int [] aRes = _parseCharRefInArray (aValue, i);
            aTarget.appendCodePoint (aRes[0]);
            i = aRes[1];
            continue;
          }
          final int nSemi = _indexOf (aValue, ';', i + 1);
          // A '&' in the replacement text came from an escaped "&#38;" in the entity value and must
          // start a well-formed reference (section 4.3.2); checked before the lookup, as an
          // undeclared
          // name may only be a validity error
          if (nSemi < 0 || !XmlChars.isName (new String (aValue, i + 1, nSemi - i - 1), m_eNameRules))
            throw fatal ("Invalid entity reference in the replacement text of entity '" + aEntity.getName () + "'");
          final XmlName aRefName = m_aSymbols.lookup (aValue,
                                                      i + 1,
                                                      nSemi - i - 1,
                                                      SymbolTable.hash (aValue, i + 1, nSemi - i - 1));
          final int nPredef = getPredefinedEntityChar (aRefName);
          if (nPredef >= 0)
            aTarget.append ((char) nPredef);
          else
          {
            final DtdEntityDecl aRef = resolveEntityInAttrValue (aRefName);
            if (aRef != null)
              appendEntityToAttrValue (aRef, aTarget);
          }
          i = nSemi + 1;
          continue;
        }
        // Section 3.3.3: white space in replacement text becomes a space, even a #xD or #xA that
        // came
        // from a character reference in the entity value
        if (c == '\t' || c == '\n' || c == '\r')
          aTarget.append (' ');
        else
          aTarget.append (c);
        i++;
      }
    }
    finally
    {
      aEntity.setInUse (false);
    }
  }

  private static int _indexOf (final char @NonNull [] a, final char c, final int nFrom)
  {
    for (int i = nFrom; i < a.length; i++)
      if (a[i] == c)
        return i;
    return -1;
  }

  /**
   * Normalises a tokenized attribute value in place: leading and trailing spaces are removed and
   * sequences of spaces collapsed.
   *
   * @param aBuf
   *        Buffer
   * @param nStart
   *        Start of the value
   * @param nEnd
   *        End of the value (exclusive)
   * @return The new end
   */
  protected static int collapseSpaces (final char @NonNull [] aBuf, final int nStart, final int nEnd)
  {
    int nOut = nStart;
    boolean bPendingSpace = false;
    for (int i = nStart; i < nEnd; i++)
    {
      final char c = aBuf[i];
      if (c == ' ')
      {
        if (nOut > nStart)
          bPendingSpace = true;
      }
      else
      {
        if (bPendingSpace)
        {
          aBuf[nOut++] = ' ';
          bPendingSpace = false;
        }
        aBuf[nOut++] = c;
      }
    }
    return nOut;
  }

  /**
   * Scans the default value of an attribute declaration and normalises it.
   */
  @NonNull
  private String _scanDefaultAttValue (@NonNull final EDtdAttributeType eType) throws IOException, SAXException
  {
    final int cQuote = read ();
    if (cQuote != '"' && cQuote != '\'')
      throw fatal ("A quoted default value is expected in the attribute-list declaration");
    final TextBuffer aTB = new TextBuffer (32);
    while (true)
    {
      if (m_nPos >= m_nEnd && !fill ())
        throw fatal ("Unterminated default value in the attribute-list declaration");
      final char c = m_aBuf[m_nPos];
      if (c == cQuote)
      {
        m_nPos++;
        break;
      }
      if (c == '<')
        throw fatal ("The character '<' is not allowed in attribute values");
      if (c == '&')
      {
        m_nPos++;
        if (peek () == '#')
        {
          m_nPos++;
          // Appended as is: a referenced white space character is not normalised (section 3.3.3)
          aTB.appendCodePoint (scanCharRefAfterHash ());
          continue;
        }
        final XmlName aRefName = requireName ("in entity reference");
        if (read () != ';')
          throw fatal ("The entity reference '&" + aRefName + "' must end with ';'");
        final int nPredef = getPredefinedEntityChar (aRefName);
        if (nPredef >= 0)
          aTB.append ((char) nPredef);
        else
        {
          final DtdEntityDecl aRef = resolveEntityInAttrValue (aRefName);
          if (aRef != null)
            appendEntityToAttrValue (aRef, aTB);
        }
        continue;
      }
      final int nCP = readCheckedCodePoint ();
      if (nCP == '\t' || nCP == '\n' || nCP == '\r')
        aTB.append (' ');
      else
        aTB.appendCodePoint (nCP);
    }
    int nLen = aTB.length ();
    if (eType.isTokenized ())
      nLen = collapseSpaces (aTB.getChars (), 0, nLen);
    return new String (aTB.getChars (), 0, nLen);
  }

  /**
   * Scans an entity value literal: parameter entity references are included (external subset only),
   * character references expanded, general entity references kept.
   */
  private char @NonNull [] _scanEntityValue () throws IOException, SAXException
  {
    final int cQuote = read ();
    if (cQuote != '"' && cQuote != '\'')
      throw fatal ("A quoted entity value or an external ID is expected in the entity declaration");
    final InputFrame aLiteralFrame = m_aFrame;
    final TextBuffer aTB = new TextBuffer (64);
    while (true)
    {
      if (m_nPos >= m_nEnd && !fill ())
      {
        if (m_aFrame != aLiteralFrame)
        {
          _popParameterEntity ();
          continue;
        }
        throw fatal ("Unterminated entity value");
      }
      final char c = m_aBuf[m_nPos];
      // A quote in the replacement text of a parameter entity is data (section 4.4.5)
      if (c == cQuote && m_aFrame == aLiteralFrame)
      {
        m_nPos++;
        break;
      }
      if (c == '%')
      {
        m_nPos++;
        final XmlName aName = requireName ("in parameter entity reference");
        if (read () != ';')
          throw fatal ("The parameter entity reference '%" + aName + "' must end with ';'");
        if (!_isInExternalSubset ())
          throw fatal ("Parameter entity references are not allowed within markup declarations in the internal subset");
        _pushParameterEntity (aName, false, true);
        continue;
      }
      if (c == '&')
      {
        m_nPos++;
        if (peek () == '#')
        {
          m_nPos++;
          aTB.appendCodePoint (scanCharRefAfterHash ());
          continue;
        }
        // General entity references are bypassed (section 4.4.7): kept as text and expanded on use
        final XmlName aName = scanName ();
        if (aName == null)
          throw fatal ("A name is expected after '&' in the entity value");
        if (read () != ';')
          throw fatal ("The entity reference '&" + aName + "' in the entity value must end with ';'");
        aTB.append ('&');
        final String sName = aName.getQName ();
        aTB.append (sName.toCharArray (), 0, sName.length ());
        aTB.append (';');
        continue;
      }
      if (c == '\r' && m_aFrame.m_aReader == null)
      {
        // from a character reference in a parameter entity: kept as is
        m_nPos++;
        aTB.append ('\r');
        continue;
      }
      aTB.appendCodePoint (readCheckedCodePoint ());
    }
    final char [] ret = new char [aTB.length ()];
    System.arraycopy (aTB.getChars (), 0, ret, 0, ret.length);
    return ret;
  }

  private void _scanEntityDecl (@NonNull final InputFrame aStartFrame) throws IOException, SAXException
  {
    _requireDeclWS ("after '<!ENTITY'");
    boolean bParameter = false;
    if (peek () == '%')
    {
      m_nPos++;
      bParameter = true;
      _requireDeclWS ("after '%' in the parameter entity declaration");
    }
    final XmlName aName = requireName ("in the entity declaration");
    checkNoColon (aName, "entity name");
    _requireDeclWS ("after the entity name '" + aName + "'");
    final String sBaseURI = getCurrentBaseURI ();
    final boolean bExternal = _isExternalDecl ();
    DtdEntityDecl aDecl;
    final int c = peek ();
    if (c == '"' || c == '\'')
    {
      final char [] aValue = _scanEntityValue ();
      aDecl = new DtdEntityDecl (aName.getQName (), bParameter, aValue, null, null, sBaseURI, null, bExternal);
    }
    else
    {
      final String [] aIDs = _scanExternalID (false);
      String sNotation = null;
      final boolean bWS = _skipDeclWS ();
      if (lookingAt ("NDATA"))
      {
        if (!bWS)
          throw fatal ("White space is required before 'NDATA'");
        if (bParameter)
          throw fatal ("A parameter entity cannot be unparsed (NDATA)");
        m_nPos += 5;
        _requireDeclWS ("after 'NDATA'");
        final XmlName aNotation = requireName ("as notation name");
        checkNoColon (aNotation, "notation name");
        sNotation = aNotation.getQName ();
      }
      aDecl = new DtdEntityDecl (aName.getQName (), bParameter, null, aIDs[0], aIDs[1], sBaseURI, sNotation, bExternal);
    }
    _endDecl (aStartFrame, "entity declaration");
    // After an unread parameter entity the declaration is only checked for syntax (section 5.1)
    if (m_bSkipDecls)
      return;
    if (!bParameter && getPredefinedEntityChar (aName) >= 0)
      _checkPredefinedDecl (aDecl);
    if (m_aDtd.addEntity (aDecl))
    {
      if (m_aDtdListener != null)
      {
        final String sReportName = bParameter ? "%" + aDecl.getName () : aDecl.getName ();
        if (aDecl.isInternal ())
          m_aDtdListener.internalEntityDecl (sReportName, aDecl.getValueAsString ());
        else
          if (aDecl.isUnparsed ())
            m_aDtdListener.unparsedEntityDecl (aDecl.getName (),
                                               aDecl.getPublicID (),
                                               _getReportedSystemID (aDecl.getSystemID (), sBaseURI),
                                               aDecl.getNotation ());
          else
            m_aDtdListener.externalEntityDecl (sReportName,
                                               aDecl.getPublicID (),
                                               _getReportedSystemID (aDecl.getSystemID (), sBaseURI));
      }
    }
    else
      warning ("The entity '" + aName + "' is declared more than once; the first declaration is used");
  }

  @Nullable
  private String _getReportedSystemID (@Nullable final String sSystemID, @Nullable final String sBaseURI)
  {
    if (sSystemID == null || !m_aSettings.isResolveDtdURIs ())
      return sSystemID;
    // XML 1.0 section 4.2.2: escaped only to retrieve the resource, reported as written (#10)
    return UriHelper.resolveAsWritten (sSystemID, sBaseURI);
  }

  private void _checkPredefinedDecl (@NonNull final DtdEntityDecl aDecl) throws SAXException
  {
    // XML 1.0 section 4.6: if declared, they must be declared as internal entities whose
    // replacement text is the single character or a character reference to it
    final String sName = aDecl.getName ();
    final char cExpected = (char) getPredefinedEntityChar (m_aSymbols.lookup (sName));
    boolean bOK = false;
    if (aDecl.isInternal ())
    {
      final String sValue = aDecl.getValueAsString ();
      if (sValue.length () == 1 && sValue.charAt (0) == cExpected && cExpected != '<' && cExpected != '&')
        bOK = true;
      else
        if (sValue.equals ("&#" + (int) cExpected + ";") ||
            sValue.toLowerCase (Locale.ROOT).equals ("&#x" + Integer.toHexString (cExpected) + ";"))
          bOK = true;
    }
    if (!bOK)
      vc ("The predefined entity '" + sName + "' is declared in an incompatible way");
  }

  private void _scanNotationDecl (@NonNull final InputFrame aStartFrame) throws IOException, SAXException
  {
    _requireDeclWS ("after '<!NOTATION'");
    final XmlName aName = requireName ("in the notation declaration");
    checkNoColon (aName, "notation name");
    _requireDeclWS ("after the notation name '" + aName + "'");
    final String [] aIDs = _scanExternalID (true);
    _endDecl (aStartFrame, "notation declaration");
    final String sBaseURI = getCurrentBaseURI ();
    final DtdNotationDecl aDecl = new DtdNotationDecl (aName.getQName (), aIDs[0], aIDs[1], sBaseURI);
    if (!m_aDtd.addNotation (aDecl))
      vc ("The notation '" + aName + "' is declared more than once (Unique Notation Name)");
    else
      if (m_aDtdListener != null)
        m_aDtdListener.notationDecl (aName.getQName (), aIDs[0], _getReportedSystemID (aIDs[1], sBaseURI));
  }
}
