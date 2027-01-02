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
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dtd.DtdAttributeDecl;
import com.helger.xmlparser.dtd.DtdContentAutomaton;
import com.helger.xmlparser.dtd.DtdElementDecl;
import com.helger.xmlparser.dtd.DtdEntityDecl;
import com.helger.xmlparser.dtd.EDtdAttributeType;
import com.helger.xmlparser.dtd.EDtdContentType;
import com.helger.xmlparser.dtd.EDtdDefaultType;

/**
 * The pull scanner: {@link #next()} returns the next token of the document and the accessors give
 * its data. Character data is handed out as a range of an internal buffer, which stays valid until
 * the next call of {@link #next()}; names are {@link XmlName} instances from the symbol table;
 * attribute values are kept as character ranges and only turned into strings on request.
 * <p>
 * Usage: {@link #setInput(InputSource)}, then {@link #next()} until {@link #END_DOCUMENT}. A scanner
 * can be reused for further documents after {@link #reset()}.
 * <p>
 * The class is not final only for the XInclude processor
 * (<code>com.helger.xmlparser.xinclude.XIncludeScanner</code>). As long as that subclass is not
 * loaded, the JIT sees a single implementation and calls to the accessors stay monomorphic: never
 * subclass it for anything else.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class XmlScanner extends AbstractDtdScanner
{
  /** A start tag (also of an empty element, followed by {@link #END_ELEMENT}) */
  public static final int START_ELEMENT = 1;
  /** An end tag */
  public static final int END_ELEMENT = 2;
  /** A chunk of character data */
  public static final int CHARACTERS = 3;
  /** A comment */
  public static final int COMMENT = 4;
  /** A processing instruction */
  public static final int PROCESSING_INSTRUCTION = 5;
  /** Start of a CDATA section (only if CDATA boundaries are reported) */
  public static final int START_CDATA = 6;
  /** End of a CDATA section (only if CDATA boundaries are reported) */
  public static final int END_CDATA = 7;
  /** The document type declaration was processed; see {@link #getDtd()} */
  public static final int DOCTYPE = 8;
  /** Start of a general entity in content (only if entity boundaries are reported) */
  public static final int START_ENTITY = 9;
  /** End of a general entity in content (only if entity boundaries are reported) */
  public static final int END_ENTITY = 10;
  /** A reference to an entity that was not read */
  public static final int SKIPPED_ENTITY = 11;
  /** The end of the document */
  public static final int END_DOCUMENT = 12;

  // the number of bindings in scope from which the prefixes are looked up in an index instead of
  // walking the bindings (a document can bring any number of them into scope)
  private static final int NS_INDEX_MIN_BINDINGS = 64;
  // up to this number of attributes, duplicates are found by comparing each with the earlier ones
  private static final int MAX_ATTRS_COMPARED = 16;

  private static final int S_PROLOG = 0;
  private static final int S_CONTENT = 1;
  private static final int S_CDATA = 2;
  private static final int S_EPILOG = 3;
  private static final int S_END = 4;

  private static final byte ATTR_SPECIFIED = 1;
  private static final byte ATTR_NSDECL = 2;

  private final boolean m_bNamespaceAware;
  private final boolean m_bReportNsAttrs;
  private final boolean m_bXmlnsURIs;
  private final boolean m_bReportEntities;
  private final boolean m_bReportCData;
  private final boolean m_bReportPredefined;
  private final SymbolTable m_aUriSymbols;
  // false if the symbol tables belong to another scanner (XInclude): they are trimmed by their owner
  private final boolean m_bOwnsSymbols;

  // S_PROLOG -> S_CONTENT at the root start tag (S_CDATA while in a CDATA section) -> S_EPILOG
  // when the root element is popped -> S_END after END_DOCUMENT
  private int m_nState;
  // an empty element tag gives START_ELEMENT, then END_ELEMENT on the next call
  private boolean m_bPendingEmptyEnd;
  // the element of an END_ELEMENT token is popped on the next call only, so that the accessors
  // (element name, URI, namespace declarations) still work for the END_ELEMENT token
  private boolean m_bPendingPop;
  private boolean m_bSeenDoctype;
  // a predefined entity reported with boundaries: 1 = its character is next, 2 = its end is next
  private int m_nPendingPredefined;

  // current text token
  private char [] m_aTextBuf;
  private int m_nTextStart;
  private int m_nTextLen;
  private boolean m_bIgnorableWS;
  // the text of a character reference or predefined entity: one character or a surrogate pair
  private final char [] m_aRefChars = new char [2];

  // current PI / entity name
  private XmlName m_aPITarget;
  private String m_sEntityName;

  // attributes of the current start tag
  private int m_nAttrCount;
  private XmlName [] m_aAttrNames = new XmlName [16];
  private String [] m_aAttrURIs = new String [16];
  private int [] m_aAttrValStart = new int [16];
  private int [] m_aAttrValLen = new int [16];
  private String [] m_aAttrValStr = new String [16];
  private byte [] m_aAttrFlags = new byte [16];
  private DtdAttributeDecl [] m_aAttrDecls = new DtdAttributeDecl [16];
  private final TextBuffer m_aAttrValues = new TextBuffer (256);
  // the attribute count of the previous start tag: its value strings are dropped at the next one
  private int m_nLastAttrCount;
  // counted while the start tag is scanned: namespace declarations and prefixed attributes
  private int m_nNsDeclAttrs;
  private int m_nPrefixedAttrs;

  // element stack
  private int m_nDepth;
  private XmlName [] m_aElemNames = new XmlName [32];
  private String [] m_aElemURIs = new String [32];
  // index of the element's first namespace binding: popping the element drops all bindings after it
  private int [] m_aElemNsStart = new int [32];
  // the entity in which the start tag was read; the end tag must be in the same one
  private InputFrame [] m_aElemFrames = new InputFrame [32];
  private DtdElementDecl [] m_aElemDecls = new DtdElementDecl [32];
  // the state of the content model automaton over the children read so far
  private int [] m_aElemStates = new int [32];

  // namespace bindings: a stack over all open elements, searched from the top; the prefixes are
  // interned and compared by identity
  private int m_nNsCount;
  private String [] m_aNsPrefixes = new String [16];
  private String [] m_aNsURIs = new String [16];
  // with at least NS_INDEX_MIN_BINDINGS bindings in scope (null before): the innermost binding of
  // each prefix, and per binding the binding of the same prefix it hides (-1 for none)
  private Map <String, Integer> m_aNsIndex;
  private int [] m_aNsHidden = new int [16];

  // validation
  private Set <String> m_aIDs;
  // IDREF value to line and column of its first use: checked against the IDs at the end of the
  // document, because a reference may come before the ID
  private Map <String, int []> m_aIDRefs;
  private boolean m_bRootSeen;

  private XmlScanner (@NonNull final XmlParserSettings aSettings,
                      @NonNull final SymbolTable aSymbols,
                      @NonNull final SymbolTable aUriSymbols,
                      final boolean bOwnsSymbols)
  {
    super (aSettings, aSymbols);
    m_bNamespaceAware = aSettings.isNamespaceAware ();
    // without namespace processing, xmlns attributes are ordinary attributes
    m_bReportNsAttrs = aSettings.isReportNamespaceAttributes () || !m_bNamespaceAware;
    m_bXmlnsURIs = aSettings.isXmlnsURIs ();
    m_bReportEntities = aSettings.isReportEntityBoundaries ();
    m_bReportCData = aSettings.isReportCDataBoundaries ();
    m_bReportPredefined = m_bReportEntities && aSettings.isReportPredefinedEntities ();
    m_aUriSymbols = aUriSymbols;
    m_bOwnsSymbols = bOwnsSymbols;
  }

  /**
   * @param aSettings
   *        The settings. The constructor copies namespace processing, validation and the reporting
   *        options (namespace attributes, xmlns URIs, entity, predefined entity and CDATA
   *        boundaries); later changes of these have no effect. All other settings (limits, entity
   *        resolver, external access, DTD loading, ...) are read when they are used. Give each
   *        scanner its own copy ({@link XmlParserSettings#clone()}) if the object may change while
   *        the scanner is in use.
   * @param aSymbols
   *        The symbol table for names. May be shared between parses of the same thread.
   */
  public XmlScanner (@NonNull final XmlParserSettings aSettings, @NonNull final SymbolTable aSymbols)
  {
    // the URI table canonicalises namespace URIs, so that they can be compared by identity
    this (aSettings, aSymbols, new SymbolTable (64, 1024), true);
  }

  /**
   * Constructor for a scanner that reads a document included into the one of another scanner
   * (XInclude): it shares the name and URI symbol tables of that scanner, so that names and URIs of
   * both compare by identity, and leaves trimming them to it.
   *
   * @param aSettings
   *        The settings. May not be <code>null</code>.
   * @param aOwner
   *        The scanner whose symbol tables are shared. May not be <code>null</code>.
   */
  protected XmlScanner (@NonNull final XmlParserSettings aSettings, @NonNull final XmlScanner aOwner)
  {
    this (aSettings, aOwner.m_aSymbols, aOwner.m_aUriSymbols, false);
  }

  /**
   * Resets the scanner for the next document and closes any open input.
   */
  public void reset ()
  {
    // before the frames are popped, which drops the buffer of the document entity
    retainDocumentBuffer ();
    while (m_aFrame != null)
      try
      {
        popFrame ();
      }
      catch (final IOException ex)
      {
        // ignore on reset
      }
    m_aBuf = null;
    m_nPos = 0;
    m_nEnd = 0;
    m_nMark = -1;
    m_nState = S_PROLOG;
    m_bPendingEmptyEnd = false;
    m_bPendingPop = false;
    m_bSeenDoctype = false;
    m_nPendingPredefined = 0;
    m_nDepth = 0;
    m_nNsCount = 0;
    m_aNsIndex = null;
    // release the value strings of the last document
    for (int i = 0; i < m_nLastAttrCount; i++)
      m_aAttrValStr[i] = null;
    m_nAttrCount = 0;
    m_nLastAttrCount = 0;
    m_nEntityExpansions = 0;
    m_nTotalEntitySize = 0;
    m_sXmlVersion = null;
    m_bXml11 = false;
    m_eNameRules = m_aSettings.getNameRules ();
    m_sDocEncoding = null;
    m_sDeclaredEncoding = null;
    m_nStandalone = 0;
    m_aIDs = null;
    m_aIDRefs = null;
    m_bRootSeen = false;
    resetDtdState ();
    if (m_bOwnsSymbols)
    {
      m_aSymbols.trimAfterParse ();
      m_aUriSymbols.trimAfterParse ();
    }
  }

  /**
   * Opens the document and reads its XML declaration.
   *
   * @param aSrc
   *        The input source. May not be <code>null</code>.
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on error in the XML declaration or encoding
   */
  public void setInput (@NonNull final InputSource aSrc) throws IOException, SAXException
  {
    reset ();
    final InputFrame aFrame = openInputSource (aSrc, null, true);
    pushFrame (aFrame);
    scanXmlDeclIfPresent (false, aFrame);
    m_sXmlVersion = aFrame.m_sVersion;
    m_sDocEncoding = aFrame.m_sEncoding;
  }

  /**
   * @return <code>true</code> if the document has an XML declaration with a version
   */
  public boolean hasXmlDeclaration ()
  {
    return m_sXmlVersion != null;
  }

  /**
   * @return The encoding name of the document entity (declared or detected), <code>null</code> for
   *         a character stream input.
   */
  @Nullable
  public String getDocumentEncoding ()
  {
    return m_sDocEncoding;
  }

  /**
   * @return The encoding named in the XML declaration (DOM Document.getXmlEncoding), or
   *         <code>null</code> if there is no declaration or it has no encoding.
   */
  @Nullable
  public String getDeclaredEncoding ()
  {
    return m_sDeclaredEncoding;
  }

  /**
   * @return The current element nesting depth (1 for the document element)
   */
  public int getDepth ()
  {
    return m_nDepth;
  }

  /**
   * @return The name of the current element (START_ELEMENT and END_ELEMENT)
   */
  @NonNull
  public XmlName getElementName ()
  {
    return m_aElemNames[m_nDepth - 1];
  }

  /**
   * @return The namespace URI of the current element, the empty string for none (and when not
   *         namespace aware)
   */
  @NonNull
  public String getElementURI ()
  {
    return m_aElemURIs[m_nDepth - 1];
  }

  /**
   * @return The number of attributes of the current START_ELEMENT token, including attributes
   *         defaulted from the DTD
   */
  public int getAttributeCount ()
  {
    return m_nAttrCount;
  }

  /**
   * @param i
   *        Attribute index
   * @return The name of the attribute
   */
  @NonNull
  public XmlName getAttributeName (final int i)
  {
    return m_aAttrNames[i];
  }

  /**
   * @param i
   *        Attribute index
   * @return The namespace URI, empty string for none.
   */
  @NonNull
  public String getAttributeURI (final int i)
  {
    return m_aAttrURIs[i];
  }

  /**
   * @param i
   *        Attribute index
   * @return The normalised value. The string is created on the first call.
   */
  @NonNull
  public String getAttributeValue (final int i)
  {
    String ret = m_aAttrValStr[i];
    if (ret == null)
    {
      ret = new String (m_aAttrValues.m_aChars, m_aAttrValStart[i], m_aAttrValLen[i]);
      m_aAttrValStr[i] = ret;
    }
    return ret;
  }

  /**
   * @return The buffer with the attribute values; see {@link #getAttributeValueStart(int)}
   */
  public char @NonNull [] getAttributeValueBuffer ()
  {
    return m_aAttrValues.m_aChars;
  }

  /**
   * @param i
   *        Attribute index
   * @return The index of the first character of the normalised value in
   *         {@link #getAttributeValueBuffer()}
   */
  public int getAttributeValueStart (final int i)
  {
    return m_aAttrValStart[i];
  }

  /**
   * @param i
   *        Attribute index
   * @return The length of the normalised value in {@link #getAttributeValueBuffer()}
   */
  public int getAttributeValueLength (final int i)
  {
    return m_aAttrValLen[i];
  }

  /**
   * @param i
   *        Attribute index
   * @return The declared type as SAX reports it, "CDATA" if undeclared.
   */
  @NonNull
  public String getAttributeType (final int i)
  {
    final DtdAttributeDecl aDecl = m_aAttrDecls[i];
    return aDecl == null ? "CDATA" : aDecl.getType ().getSaxName ();
  }

  /**
   * @param i
   *        Attribute index
   * @return The declaration of the attribute or <code>null</code>
   */
  @Nullable
  public DtdAttributeDecl getAttributeDecl (final int i)
  {
    return m_aAttrDecls[i];
  }

  /**
   * @param i
   *        Attribute index
   * @return <code>true</code> if the attribute is specified in the document, <code>false</code> if
   *         it is defaulted from the DTD
   */
  public boolean isAttributeSpecified (final int i)
  {
    return (m_aAttrFlags[i] & ATTR_SPECIFIED) != 0;
  }

  /**
   * @param i
   *        Attribute index
   * @return <code>true</code> if the attribute is a namespace declaration
   */
  public boolean isAttributeNamespaceDecl (final int i)
  {
    return (m_aAttrFlags[i] & ATTR_NSDECL) != 0;
  }

  /**
   * @return The number of namespace declarations of the current element (START_ELEMENT and
   *         END_ELEMENT)
   */
  public int getNamespaceDeclCount ()
  {
    return m_nNsCount - m_aElemNsStart[m_nDepth - 1];
  }

  /**
   * @param i
   *        Index of the namespace declaration, 0-based, less than {@link #getNamespaceDeclCount()}
   * @return The declared prefix of the current element, "" for the default namespace
   */
  @NonNull
  public String getNamespaceDeclPrefix (final int i)
  {
    return m_aNsPrefixes[m_aElemNsStart[m_nDepth - 1] + i];
  }

  /**
   * @param i
   *        Index of the namespace declaration, 0-based, less than {@link #getNamespaceDeclCount()}
   * @return The declared namespace URI of the current element, "" if the default namespace or (XML
   *         1.1) the prefix is undeclared
   */
  @NonNull
  public String getNamespaceDeclURI (final int i)
  {
    return m_aNsURIs[m_aElemNsStart[m_nDepth - 1] + i];
  }

  /**
   * @return The number of namespace bindings in scope (of all open elements, including those of the
   *         current START_ELEMENT or END_ELEMENT token), see {@link #getNamespaceBindingPrefix(int)}.
   *         The predeclared prefixes xml and xmlns are not included.
   */
  public int getNamespaceBindingCount ()
  {
    return m_nNsCount;
  }

  /**
   * @param i
   *        Index of the binding, 0-based, less than {@link #getNamespaceBindingCount()}. Bindings
   *        of inner elements have higher indices, so a prefix is bound to the URI of its binding
   *        with the highest index.
   * @return The prefix of the binding, "" for the default namespace
   */
  @NonNull
  public String getNamespaceBindingPrefix (final int i)
  {
    return m_aNsPrefixes[i];
  }

  /**
   * @param i
   *        Index of the binding, 0-based, less than {@link #getNamespaceBindingCount()}
   * @return The URI of the binding, "" if the default namespace or (XML 1.1) the prefix is
   *         undeclared
   */
  @NonNull
  public String getNamespaceBindingURI (final int i)
  {
    return m_aNsURIs[i];
  }

  /**
   * Resolves a prefix with the bindings in scope.
   *
   * @param sPrefix
   *        The prefix, "" for the default namespace
   * @return The URI or <code>null</code> if unbound
   */
  @Nullable
  public String getNamespaceURI (@NonNull final String sPrefix)
  {
    // the bindings are looked up by identity of the interned prefix
    return _lookupNamespace (sPrefix.intern ());
  }

  /**
   * @return The buffer of the current CHARACTERS or COMMENT token
   */
  public char @NonNull [] getTextBuffer ()
  {
    return m_aTextBuf;
  }

  /**
   * @return The index of the first character of the current token in {@link #getTextBuffer()}
   */
  public int getTextStart ()
  {
    return m_nTextStart;
  }

  /**
   * @return The number of characters of the current token in {@link #getTextBuffer()}
   */
  public int getTextLength ()
  {
    return m_nTextLen;
  }

  /**
   * @return The text of the current CHARACTERS or COMMENT token as a new string
   */
  @NonNull
  public String getText ()
  {
    return new String (m_aTextBuf, m_nTextStart, m_nTextLen);
  }

  /**
   * @return <code>true</code> if the current CHARACTERS token is white space in element content
   *         (ignorable white space)
   */
  public boolean isIgnorableWhitespace ()
  {
    return m_bIgnorableWS;
  }

  /**
   * @return <code>true</code> if the current CHARACTERS token is inside a CDATA section
   */
  public boolean isInCData ()
  {
    return m_nState == S_CDATA;
  }

  /**
   * @return The target of the current PROCESSING_INSTRUCTION token
   */
  @NonNull
  public XmlName getPITarget ()
  {
    return m_aPITarget;
  }

  /**
   * @return The data of the current PROCESSING_INSTRUCTION token
   */
  @NonNull
  public String getPIData ()
  {
    return tokString ();
  }

  /**
   * @return The name of the entity of START_ENTITY, END_ENTITY and SKIPPED_ENTITY
   */
  @NonNull
  public String getEntityName ()
  {
    return m_sEntityName;
  }

  private void _pushElement (@NonNull final XmlName aName, @Nullable final DtdElementDecl aDecl, final int nNsStart) throws SAXException
  {
    if (m_nDepth == m_aElemNames.length)
    {
      final int nNew = m_nDepth * 2;
      m_aElemNames = Arrays.copyOf (m_aElemNames, nNew);
      m_aElemURIs = Arrays.copyOf (m_aElemURIs, nNew);
      m_aElemNsStart = Arrays.copyOf (m_aElemNsStart, nNew);
      m_aElemFrames = Arrays.copyOf (m_aElemFrames, nNew);
      m_aElemDecls = Arrays.copyOf (m_aElemDecls, nNew);
      m_aElemStates = Arrays.copyOf (m_aElemStates, nNew);
    }
    final int nMaxDepth = m_aSettings.getMaxElementDepth ();
    if (nMaxDepth > 0 && m_nDepth >= nMaxDepth)
      throw fatal ("The element '" + aName + "' has a depth that exceeds the limit of " + nMaxDepth);
    m_aElemNames[m_nDepth] = aName;
    m_aElemNsStart[m_nDepth] = nNsStart;
    m_aElemFrames[m_nDepth] = m_aFrame;
    m_aElemDecls[m_nDepth] = aDecl;
    m_aElemStates[m_nDepth] = DtdContentAutomaton.START;
    m_nDepth++;
  }

  private void _popElement ()
  {
    m_bPendingPop = false;
    m_nDepth--;
    final int nNsStart = m_aElemNsStart[m_nDepth];
    if (m_aNsIndex != null)
      _unindexBindings (nNsStart);
    m_nNsCount = nNsStart;
    if (m_nDepth == 0)
      m_nState = S_EPILOG;
  }

  @Nullable
  private String _lookupNamespace (@NonNull final String sPrefix)
  {
    int nFound = -1;
    if (m_aNsIndex != null)
    {
      // many bindings in scope: walking them for every name would be quadratic
      final Integer aIndex = m_aNsIndex.get (sPrefix);
      if (aIndex != null)
        nFound = aIndex.intValue ();
    }
    else
    {
      final String [] aPrefixes = m_aNsPrefixes;
      // from the top, so that the innermost declaration wins
      for (int i = m_nNsCount - 1; i >= 0; i--)
        if (aPrefixes[i] == sPrefix)
        {
          nFound = i;
          break;
        }
    }
    if (nFound >= 0)
    {
      final String sURI = m_aNsURIs[nFound];
      // Namespaces in XML 1.1: a prefix undeclared with xmlns:p="" is unbound
      return sURI.isEmpty () && !sPrefix.isEmpty () ? null : sURI;
    }
    // "xml" is bound by definition and needs no declaration; an undeclared default namespace is
    // no namespace
    if (sPrefix == "xml")
      return XML_NS_URI;
    if (sPrefix.isEmpty ())
      return "";
    return null;
  }

  private void _indexBinding (final int nBinding)
  {
    // the prefixes are interned, so an identity map is enough, and its hash is not chosen by the
    // document
    final Integer aHidden = m_aNsIndex.put (m_aNsPrefixes[nBinding], Integer.valueOf (nBinding));
    m_aNsHidden[nBinding] = aHidden == null ? -1 : aHidden.intValue ();
  }

  private void _unindexBindings (final int nNewCount)
  {
    // from the top, so that each binding brings back the one it hid
    for (int i = m_nNsCount - 1; i >= nNewCount; i--)
    {
      final int nHidden = m_aNsHidden[i];
      if (nHidden < 0)
        m_aNsIndex.remove (m_aNsPrefixes[i]);
      else
        m_aNsIndex.put (m_aNsPrefixes[i], Integer.valueOf (nHidden));
    }
  }

  private void _bindNamespace (@NonNull final String sPrefix, @NonNull final String sURI)
  {
    if (m_nNsCount == m_aNsPrefixes.length)
    {
      m_aNsPrefixes = Arrays.copyOf (m_aNsPrefixes, m_nNsCount * 2);
      m_aNsURIs = Arrays.copyOf (m_aNsURIs, m_nNsCount * 2);
      m_aNsHidden = Arrays.copyOf (m_aNsHidden, m_nNsCount * 2);
    }
    m_aNsPrefixes[m_nNsCount] = sPrefix;
    m_aNsURIs[m_nNsCount] = sURI;
    m_nNsCount++;
    if (m_aNsIndex != null)
      _indexBinding (m_nNsCount - 1);
    else
      if (m_nNsCount >= NS_INDEX_MIN_BINDINGS)
      {
        // kept for the rest of the document once built
        m_aNsIndex = new IdentityHashMap <> ();
        for (int i = 0; i < m_nNsCount; i++)
          _indexBinding (i);
      }
  }

  @NonNull
  private String _getAttrValueURI (final int i)
  {
    final int nStart = m_aAttrValStart[i];
    final int nLen = m_aAttrValLen[i];
    final char [] aChars = m_aAttrValues.m_aChars;
    // the symbol table interns the string, so the URI compares by identity with XML_NS_URI and
    // XMLNS_NS_URI, and one string is shared by all declarations of the same URI
    return m_aUriSymbols.lookup (aChars, nStart, nLen, SymbolTable.hash (aChars, nStart, nLen)).getQName ();
  }

  private boolean _isPrefixedAttr (final int i)
  {
    return (m_aAttrFlags[i] & ATTR_NSDECL) == 0 && !m_aAttrURIs[i].isEmpty ();
  }

  private boolean _isSameExpandedName (final int j, final int i)
  {
    // URIs and local names are interned
    return m_aAttrURIs[j] == m_aAttrURIs[i] &&
           (m_aAttrFlags[j] & ATTR_NSDECL) == 0 &&
           m_aAttrNames[j].getLocalName () == m_aAttrNames[i].getLocalName ();
  }

  @NonNull
  private SAXException _createDuplicateExpandedName (@NonNull final XmlName aElemName,
                                                     final int j,
                                                     final int i) throws SAXException
  {
    return fatal ("The attributes '" +
                  m_aAttrNames[j] +
                  "' and '" +
                  m_aAttrNames[i] +
                  "' of element '" +
                  aElemName +
                  "' have the same expanded name");
  }

  private void _processNamespaces (@NonNull final XmlName aElemName) throws SAXException
  {
    final int nAttrCount = m_nAttrCount;
    // 1. declarations, before anything is resolved: a declaration applies to the element that
    // carries it and to all its attributes, whatever their order. The checks of the reserved
    // prefixes and names are the constraints of Namespaces in XML 1.0, section 3; violating them is
    // a namespace well-formedness error, hence fatal
    if (m_nNsDeclAttrs > 0)
      for (int i = 0; i < nAttrCount; i++)
      {
        final XmlName aName = m_aAttrNames[i];
        final String sQName = aName.getQName ();
        if (sQName == "xmlns")
        {
          final String sURI = _getAttrValueURI (i);
          if (sURI == XML_NS_URI || sURI == XMLNS_NS_URI)
            throw fatal ("The namespace '" + sURI + "' must not be declared as the default namespace");
          _bindNamespace ("", sURI);
          m_aAttrFlags[i] |= ATTR_NSDECL;
        }
        else
          if (aName.getPrefix () == "xmlns")
          {
            if (!aName.isValidQName (m_eNameRules))
              throw fatal ("The namespace declaration '" + sQName + "' is not a valid qualified name");
            final String sPrefix = aName.getLocalName ();
            final String sURI = _getAttrValueURI (i);
            if (sPrefix == "xmlns")
              throw fatal ("The prefix 'xmlns' must not be declared");
            if (sPrefix == "xml")
            {
              if (sURI != XML_NS_URI)
                throw fatal ("The prefix 'xml' must not be bound to any namespace other than its usual one");
            }
            else
              if (sURI == XML_NS_URI)
                throw fatal ("The namespace '" + XML_NS_URI + "' must only be bound to the prefix 'xml'");
            if (sURI == XMLNS_NS_URI)
              throw fatal ("The namespace '" + XMLNS_NS_URI + "' must not be declared");
            // Namespaces in XML 1.1 section 5: a prefix may be undeclared in an XML 1.1 document
            if (sURI.isEmpty () && !m_bXml11)
              throw fatal ("The prefix '" + sPrefix + "' must not be undeclared (empty namespace name) in XML 1.0");
            // "xml" is predeclared: a (correct) declaration binds nothing and reports no prefix mapping
            if (sPrefix != "xml")
              _bindNamespace (sPrefix, sURI);
            m_aAttrFlags[i] |= ATTR_NSDECL;
          }
      }
    // 2. element
    if (!aElemName.isValidQName (m_eNameRules))
      throw fatal ("The element name '" + aElemName + "' is not a valid qualified name");
    final String sElemPrefix = aElemName.getPrefix ();
    if (sElemPrefix == "xmlns")
      throw fatal ("The element name '" + aElemName + "' must not use the prefix 'xmlns'");
    final String sElemURI = _lookupNamespace (sElemPrefix);
    if (sElemURI == null)
      throw fatal ("The prefix '" + sElemPrefix + "' for element '" + aElemName + "' is not bound");
    m_aElemURIs[m_nDepth - 1] = sElemURI;
    // 3. attributes (unprefixed ones are in no namespace, as set by _addAttribute)
    // Fast path: without declarations and prefixed attributes all URIs are already right, and
    // unprefixed duplicates were already found by _checkDuplicateAttributes
    if (m_nNsDeclAttrs == 0 && m_nPrefixedAttrs == 0)
    {
      for (int i = 0; i < nAttrCount; i++)
        if (!m_aAttrNames[i].isValidQName (m_eNameRules))
          throw fatal ("The attribute name '" + m_aAttrNames[i] + "' is not a valid qualified name");
      return;
    }
    int nPrefixed = 0;
    for (int i = 0; i < nAttrCount; i++)
    {
      if ((m_aAttrFlags[i] & ATTR_NSDECL) != 0)
      {
        m_aAttrURIs[i] = m_bXmlnsURIs ? XMLNS_NS_URI : "";
        continue;
      }
      final XmlName aName = m_aAttrNames[i];
      if (!aName.isValidQName (m_eNameRules))
        throw fatal ("The attribute name '" + aName + "' is not a valid qualified name");
      final String sPrefix = aName.getPrefix ();
      if (sPrefix.isEmpty ())
        m_aAttrURIs[i] = "";
      else
      {
        final String sURI = _lookupNamespace (sPrefix);
        if (sURI == null)
          throw fatal ("The prefix '" + sPrefix + "' for attribute '" + aName + "' of element '" + aElemName + "' is not bound");
        m_aAttrURIs[i] = sURI;
        nPrefixed++;
      }
    }
    // 4. duplicate expanded names (Namespaces in XML 1.0, section 6.3): two different prefixes may
    // be bound to the same URI. Only prefixed attributes can collide, as unprefixed ones are in no
    // namespace and equal names were already rejected; URIs and local names are interned
    if (nPrefixed > MAX_ATTRS_COMPARED)
    {
      // many prefixed attributes: a set keeps a hostile tag from costing quadratic time. The keys
      // are in Clark notation, unique as a local name contains no '}'; strings as keys, because
      // HashMap keeps colliding comparable keys in a tree
      final Set <String> aSeen = new HashSet <> ();
      for (int i = 0; i < nAttrCount; i++)
        if (_isPrefixedAttr (i) && !aSeen.add ("{" + m_aAttrURIs[i] + "}" + m_aAttrNames[i].getLocalName ()))
          for (int j = 0; j < i; j++)
            if (_isSameExpandedName (j, i))
              throw _createDuplicateExpandedName (aElemName, j, i);
    }
    else
      if (nPrefixed > 0 && nAttrCount > 1)
        for (int i = 0; i < nAttrCount; i++)
          if (_isPrefixedAttr (i))
            for (int j = 0; j < i; j++)
              if (_isSameExpandedName (j, i))
                throw _createDuplicateExpandedName (aElemName, j, i);
    // 5. remove namespace declarations from the attribute list
    // (by attribute count: a declaration of the predeclared "xml" prefix binds nothing)
    if (!m_bReportNsAttrs && m_nNsDeclAttrs > 0)
    {
      int nOut = 0;
      for (int i = 0; i < nAttrCount; i++)
      {
        if ((m_aAttrFlags[i] & ATTR_NSDECL) != 0)
          continue;
        if (nOut != i)
        {
          m_aAttrNames[nOut] = m_aAttrNames[i];
          m_aAttrURIs[nOut] = m_aAttrURIs[i];
          m_aAttrValStart[nOut] = m_aAttrValStart[i];
          m_aAttrValLen[nOut] = m_aAttrValLen[i];
          m_aAttrValStr[nOut] = m_aAttrValStr[i];
          m_aAttrFlags[nOut] = m_aAttrFlags[i];
          m_aAttrDecls[nOut] = m_aAttrDecls[i];
        }
        nOut++;
      }
      for (int i = nOut; i < nAttrCount; i++)
        m_aAttrValStr[i] = null;
      m_nAttrCount = nOut;
    }
  }

  private void _growAttrs ()
  {
    final int nNew = m_aAttrNames.length * 2;
    m_aAttrNames = Arrays.copyOf (m_aAttrNames, nNew);
    m_aAttrURIs = Arrays.copyOf (m_aAttrURIs, nNew);
    m_aAttrValStart = Arrays.copyOf (m_aAttrValStart, nNew);
    m_aAttrValLen = Arrays.copyOf (m_aAttrValLen, nNew);
    m_aAttrValStr = Arrays.copyOf (m_aAttrValStr, nNew);
    m_aAttrFlags = Arrays.copyOf (m_aAttrFlags, nNew);
    m_aAttrDecls = Arrays.copyOf (m_aAttrDecls, nNew);
  }

  /**
   * Scans an attribute value after the opening quote into the attribute value buffer, normalised
   * (white space to space, references expanded).
   */
  private void _scanAttrValue (final char cQuote) throws IOException, SAXException
  {
    final TextBuffer aTB = m_aAttrValues;
    while (true)
    {
      final char [] aBuf = m_aBuf;
      final int nEnd = m_nEnd;
      int nPos = m_nPos;
      final int nRunStart = nPos;
      final byte [] aStop = m_bXml11 ? _getXml11AttrStop () : XmlChars.ATTR_STOP;
      while (nPos < nEnd && aStop[aBuf[nPos]] == 0)
        nPos++;
      if (nPos > nRunStart)
        aTB.append (aBuf, nRunStart, nPos - nRunStart);
      m_nPos = nPos;
      if (nPos >= nEnd)
      {
        if (!fill ())
          throw fatal ("The attribute value is not terminated");
        continue;
      }
      final char c = aBuf[nPos];
      if (c == cQuote)
      {
        m_nPos = nPos + 1;
        return;
      }
      switch (c)
      {
        case '"':
        case '\'':
          // the other quote character is plain text
          aTB.append (c);
          m_nPos++;
          break;
        case '\t':
        case '\n':
        case '\r':
          // read () turns CR LF into one line end first (section 2.11), which then becomes one
          // space (attribute value normalisation, section 3.3.3)
          read ();
          aTB.append (' ');
          break;
        case '<':
          throw fatal ("The value of an attribute must not contain the '<' character");
        case '&':
        {
          m_nPos++;
          if (peek () == '#')
          {
            m_nPos++;
            // appended as is: a white space character from a reference is not normalised
            aTB.appendCodePoint (scanCharRefAfterHash ());
            break;
          }
          final XmlName aRefName = scanName ();
          if (aRefName == null)
            throw fatal ("The entity name must immediately follow the '&' in the entity reference");
          if (read () != ';')
            throw fatal ("The reference to entity '" + aRefName + "' must end with the ';' delimiter");
          final int nPredef = getPredefinedEntityChar (aRefName);
          if (nPredef >= 0)
            aTB.append ((char) nPredef);
          else
          {
            final DtdEntityDecl aEntity = resolveEntityInAttrValue (aRefName);
            if (aEntity != null)
            {
              if (aEntity.isUnparsed ())
                throw fatal ("The unparsed entity '" + aRefName + "' must not be referenced");
              appendEntityToAttrValue (aEntity, aTB);
            }
          }
          break;
        }
        default:
          // a surrogate or a character that is not allowed: checked one at a time
          aTB.appendCodePoint (readCheckedCodePoint ());
          break;
      }
    }
  }

  private void _addAttribute (@NonNull final XmlName aName, final int nValStart, final int nValLen, final byte nFlags) throws SAXException
  {
    if (m_nAttrCount == m_aAttrNames.length)
      _growAttrs ();
    final int nLimit = m_aSettings.getElementAttributeLimit ();
    if (nLimit > 0 && m_nAttrCount >= nLimit)
      throw fatal ("The number of attributes exceeds the limit of " + nLimit);
    final int i = m_nAttrCount++;
    // counted here so that _processNamespaces can skip the work for tags without them
    if (aName.hasPrefix ())
    {
      if (aName.getPrefix () == "xmlns")
        m_nNsDeclAttrs++;
      else
        m_nPrefixedAttrs++;
    }
    else
      if (aName.getQName () == "xmlns")
        m_nNsDeclAttrs++;
    m_aAttrNames[i] = aName;
    m_aAttrURIs[i] = "";
    m_aAttrValStart[i] = nValStart;
    m_aAttrValLen[i] = nValLen;
    m_aAttrValStr[i] = null;
    m_aAttrFlags[i] = nFlags;
    m_aAttrDecls[i] = null;
  }

  private void _checkDuplicateAttributes (@NonNull final XmlName aElemName) throws SAXException
  {
    final int n = m_nAttrCount;
    if (n < 2)
      return;
    // names are interned, so identity is equality. Few attributes: a quadratic loop is cheaper than
    // a set; many attributes: a set keeps a hostile tag from costing quadratic time
    if (n <= MAX_ATTRS_COMPARED)
    {
      for (int i = 1; i < n; i++)
      {
        final XmlName aName = m_aAttrNames[i];
        for (int j = 0; j < i; j++)
          if (m_aAttrNames[j] == aName)
            throw fatal ("Attribute '" + aName + "' was already specified for element '" + aElemName + "'");
      }
    }
    else
    {
      final Set <XmlName> aSeen = new HashSet <> ();
      for (int i = 0; i < n; i++)
        if (!aSeen.add (m_aAttrNames[i]))
          throw fatal ("Attribute '" + m_aAttrNames[i] + "' was already specified for element '" + aElemName + "'");
    }
  }

  private boolean _isAttrSpecified (@NonNull final XmlName aName, final int nCount)
  {
    for (int i = 0; i < nCount; i++)
      if (m_aAttrNames[i] == aName)
        return true;
    return false;
  }

  private void _addIDRef (@NonNull final String sRef)
  {
    if (m_aIDRefs == null)
      m_aIDRefs = new HashMap <> ();
    m_aIDRefs.putIfAbsent (sRef, new int [] { getLineNumber (), getColumnNumber () });
  }

  // Names in ID, IDREF(S), ENTITY(IES) values must be colon free with namespaces (Namespaces in
  // XML 1.0, section 7)
  private boolean _isValidName (@NonNull final String s)
  {
    return m_bNamespaceAware ? XmlChars.isNCName (s, m_eNameRules) : XmlChars.isName (s, m_eNameRules);
  }

  // The message is only built when there is an error: the validation runs for every attribute
  private void _attrValueError (@NonNull final DtdAttributeDecl aDecl,
                                @NonNull final String sValue,
                                @NonNull final String sProblem) throws SAXException
  {
    error ("Attribute '" + aDecl.getName () + "' with value '" + sValue + "' " + sProblem);
  }

  private void _validateAttrValue (@NonNull final DtdAttributeDecl aDecl, @NonNull final String sValue) throws SAXException
  {
    // validity constraints of section 3.3.1: reported as errors, the parse goes on
    switch (aDecl.getType ())
    {
      case ID:
        if (!_isValidName (sValue))
          _attrValueError (aDecl, sValue, "must be a valid name (ID)");
        else
        {
          if (m_aIDs == null)
            m_aIDs = new HashSet <> ();
          if (!m_aIDs.add (sValue))
            error ("The ID value '" + sValue + "' is not unique (ID)");
        }
        break;
      case IDREF:
        if (!_isValidName (sValue))
          _attrValueError (aDecl, sValue, "must be a valid name (IDREF)");
        else
          _addIDRef (sValue);
        break;
      case IDREFS:
        if (sValue.isEmpty ())
          _attrValueError (aDecl, sValue, "must be a list of names (IDREFS)");
        else
          for (final String s : StringSplitHelper.getExploded (' ', sValue))
            if (!_isValidName (s))
              _attrValueError (aDecl, sValue, "must be a list of names (IDREFS)");
            else
              _addIDRef (s);
        break;
      case ENTITY:
      case ENTITIES:
      {
        if (sValue.isEmpty ())
        {
          _attrValueError (aDecl, sValue, "must name an unparsed entity (Entity Name)");
          break;
        }
        for (final String s : StringSplitHelper.getExploded (' ', sValue))
        {
          if (aDecl.getType () == EDtdAttributeType.ENTITY && s.length () != sValue.length ())
          {
            _attrValueError (aDecl, sValue, "must be a single name (Entity Name)");
            break;
          }
          final DtdEntityDecl aEntity = m_aDtd.getGeneralEntity (s);
          if (!_isValidName (s))
            _attrValueError (aDecl, sValue, "must be a colon free name (Entity Name)");
          else
            if (aEntity == null || !aEntity.isUnparsed ())
              _attrValueError (aDecl, sValue, "must name an unparsed entity declared in the DTD (Entity Name)");
        }
        break;
      }
      case NMTOKEN:
        if (!XmlChars.isNmtoken (sValue, m_eNameRules))
          _attrValueError (aDecl, sValue, "must be a valid name token (Name Token)");
        break;
      case NMTOKENS:
        if (sValue.isEmpty ())
          _attrValueError (aDecl, sValue, "must be a list of name tokens (Name Token)");
        else
          for (final String s : StringSplitHelper.getExploded (' ', sValue))
            if (!XmlChars.isNmtoken (s, m_eNameRules))
              _attrValueError (aDecl, sValue, "must be a list of name tokens (Name Token)");
        break;
      case NOTATION:
      case ENUMERATION:
      {
        boolean bFound = false;
        for (final String s : aDecl.getEnumeration ())
          if (s.equals (sValue))
          {
            bFound = true;
            break;
          }
        if (!bFound)
          _attrValueError (aDecl,
                           sValue,
                           "must be one of the declared values (" +
                                   (aDecl.getType () == EDtdAttributeType.NOTATION ? "Notation Attributes"
                                                                                   : "Enumeration") +
                                   ")");
        break;
      }
      default:
        break;
    }
    if (aDecl.getDefaultType () == EDtdDefaultType.FIXED && !sValue.equals (aDecl.getDefaultValue ()))
      _attrValueError (aDecl, sValue, "must have the fixed value '" + aDecl.getDefaultValue () + "' (Attribute Default Value Legal)");
  }

  /**
   * Applies the attribute declarations: types, normalisation of tokenized values, default values,
   * and (if validating) the attribute validity constraints.
   */
  private void _processAttributesWithDtd (@NonNull final XmlName aElemName,
                                          @Nullable final DtdElementDecl aDecl) throws SAXException
  {
    final int nSpecified = m_nAttrCount;
    for (int i = 0; i < nSpecified; i++)
    {
      final DtdAttributeDecl aAttrDecl = aDecl == null ? null : aDecl.getAttribute (m_aAttrNames[i]);
      m_aAttrDecls[i] = aAttrDecl;
      if (aAttrDecl == null)
      {
        if (m_bValidating)
          error ("Attribute '" + m_aAttrNames[i] + "' must be declared for element type '" + aElemName + "'");
        continue;
      }
      if (aAttrDecl.getType ().isTokenized ())
      {
        // the second step of section 3.3.3 for non-CDATA types, in place: only shortens the value
        final int nStart = m_aAttrValStart[i];
        final int nOldLen = m_aAttrValLen[i];
        final int nNewEnd = collapseSpaces (m_aAttrValues.m_aChars, nStart, nStart + nOldLen);
        if (nNewEnd - nStart != nOldLen)
        {
          m_aAttrValLen[i] = nNewEnd - nStart;
          if (m_nStandalone == 1 && aAttrDecl.isExternal ())
            vc ("The value of attribute '" +
                m_aAttrNames[i] +
                "' is changed by normalisation, but declared in external markup in a standalone document (Standalone Document Declaration)");
        }
      }
      if (m_bValidating)
        _validateAttrValue (aAttrDecl, getAttributeValue (i));
    }
    if (aDecl == null)
      return;
    // add the defaulted attributes after the specified ones
    for (final DtdAttributeDecl aAttrDecl : aDecl.getAttributes ())
    {
      if (_isAttrSpecified (aAttrDecl.getName (), nSpecified))
        continue;
      if (aAttrDecl.getDefaultType () == EDtdDefaultType.REQUIRED)
        vc ("Attribute '" + aAttrDecl.getName () + "' is required for element type '" + aElemName + "' (Required Attribute)");
      else
        if (aAttrDecl.hasDefaultValue ())
        {
          if (m_nStandalone == 1 && aAttrDecl.isExternal ())
            vc ("Attribute '" +
                aAttrDecl.getName () +
                "' gets its default value from external markup in a standalone document (Standalone Document Declaration)");
          final String sValue = aAttrDecl.getDefaultValue ();
          final int nStart = m_aAttrValues.length ();
          m_aAttrValues.append (sValue.toCharArray (), 0, sValue.length ());
          _addAttribute (aAttrDecl.getName (), nStart, sValue.length (), (byte) 0);
          final int i = m_nAttrCount - 1;
          m_aAttrDecls[i] = aAttrDecl;
          // the string exists already: no need to create it again on request
          m_aAttrValStr[i] = sValue;
          if (m_bValidating)
          {
            final EDtdAttributeType eType = aAttrDecl.getType ();
            if (eType == EDtdAttributeType.IDREF || eType == EDtdAttributeType.IDREFS)
              for (final String s : StringSplitHelper.getExploded (' ', sValue))
                _addIDRef (s);
            else
              if (eType == EDtdAttributeType.ENTITY || eType == EDtdAttributeType.ENTITIES)
                _validateAttrValue (aAttrDecl, sValue);
          }
        }
    }
  }

  private void _validateChildElement (@NonNull final XmlName aName, @Nullable final DtdElementDecl aDecl) throws SAXException
  {
    if (aDecl == null || !aDecl.isDeclared ())
      error ("Element type '" + aName + "' must be declared (Element Valid)");
    if (m_nDepth == 0)
      return;
    final int nParent = m_nDepth - 1;
    final DtdElementDecl aParent = m_aElemDecls[nParent];
    if (aParent == null)
      return;
    switch (aParent.getContentType ())
    {
      case EMPTY:
        error ("The element type '" + aParent.getName () + "' is declared EMPTY but contains the element '" + aName + "'");
        break;
      case MIXED:
        if (!aParent.getMixedNames ().contains (aName))
          error ("The element '" + aName + "' is not allowed in the mixed content of '" + aParent.getName () + "'");
        break;
      case CHILDREN:
      {
        final int nState = m_aElemStates[nParent];
        // once in the error state, the content of this parent is not reported again
        if (nState != DtdContentAutomaton.ERROR)
        {
          final int nNext = aParent.getAutomaton ().next (nState, aName);
          if (nNext == DtdContentAutomaton.ERROR)
            error ("The element '" +
                   aName +
                   "' is not allowed here in the content of '" +
                   aParent.getName () +
                   "'; expected: " +
                   aParent.getAutomaton ().getExpected (nState) +
                   " (Element Valid)");
          m_aElemStates[nParent] = nNext;
        }
        break;
      }
      default:
        break;
    }
  }

  private void _validateEndElement () throws SAXException
  {
    final int nCur = m_nDepth - 1;
    final DtdElementDecl aDecl = m_aElemDecls[nCur];
    if (aDecl != null && aDecl.getContentType () == EDtdContentType.CHILDREN)
    {
      final int nState = m_aElemStates[nCur];
      if (nState != DtdContentAutomaton.ERROR && !aDecl.getAutomaton ().isFinal (nState))
        error ("The content of element '" +
               aDecl.getName () +
               "' is incomplete; expected: " +
               aDecl.getAutomaton ().getExpected (nState) +
               " (Element Valid)");
    }
  }

  /**
   * Checks character data against the content type of the current element and decides whether it
   * is ignorable white space.
   *
   * @param bDirect
   *        <code>true</code> if the characters come from a character reference or a CDATA section,
   *        which never count as white space in element content
   */
  private void _checkText (final boolean bDirect) throws SAXException
  {
    m_bIgnorableWS = false;
    if (m_nDepth == 0 || m_aDtd == null)
      return;
    final DtdElementDecl aDecl = m_aElemDecls[m_nDepth - 1];
    if (aDecl == null)
      return;
    final EDtdContentType eType = aDecl.getContentType ();
    if (eType == EDtdContentType.CHILDREN)
    {
      final boolean bWS = XmlChars.isAllWS (m_aTextBuf, m_nTextStart, m_nTextLen);
      if (bWS && !bDirect)
      {
        m_bIgnorableWS = true;
        // the constraint is about white space occurring directly in the element, not in an entity
        if (m_nStandalone == 1 && aDecl.isExternal () && m_aFrame.m_aEntity == null)
          vc ("White space occurs in the element content of '" +
              aDecl.getName () +
              "', which is declared in external markup in a standalone document (Standalone Document Declaration)");
      }
      else
        if (m_bValidating)
          error ("Character data is not allowed in the element content of '" + aDecl.getName () + "' (Element Valid)");
    }
    else
      if (eType == EDtdContentType.EMPTY && m_bValidating && m_nTextLen > 0)
        error ("The element '" + aDecl.getName () + "' is declared EMPTY but has content (Element Valid)");
  }

  private void _checkEmptyContent (@NonNull final String sWhat) throws SAXException
  {
    if (!m_bValidating || m_nDepth == 0)
      return;
    final DtdElementDecl aDecl = m_aElemDecls[m_nDepth - 1];
    // EMPTY allows no content at all: not even comments, PIs or a reference to an empty entity
    if (aDecl != null && aDecl.getContentType () == EDtdContentType.EMPTY)
      error ("The element '" + aDecl.getName () + "' is declared EMPTY but contains " + sWhat + " (Element Valid)");
  }

  private void _validateEndDocument () throws SAXException
  {
    if (m_aIDRefs != null)
      for (final Map.Entry <String, int []> aEntry : m_aIDRefs.entrySet ())
        if (m_aIDs == null || !m_aIDs.contains (aEntry.getKey ()))
          error ("The IDREF '" + aEntry.getKey () + "' does not match the value of any ID attribute (IDREF)");
  }

  private int _scanStartTag () throws IOException, SAXException
  {
    final XmlName aName = scanName ();
    if (aName == null)
      throw fatal ("The markup in the document following the root element must be well-formed (invalid start tag)");
    // the root element of a document without DOCTYPE: an EntityResolver2 may still supply an
    // external subset, which needs the root element name
    if (!m_bRootSeen && !m_bSeenDoctype)
      scanExternalSubsetWithoutDoctype (aName);
    // the values of the previous start tag are no longer valid: drop their strings and reuse the
    // value buffer
    for (int i = 0; i < m_nLastAttrCount; i++)
      m_aAttrValStr[i] = null;
    m_nAttrCount = 0;
    m_nNsDeclAttrs = 0;
    m_nPrefixedAttrs = 0;
    m_aAttrValues.m_nLen = 0;
    boolean bEmpty = false;
    while (true)
    {
      // inline white space skipping
      boolean bWS = false;
      char c;
      while (true)
      {
        if (m_nPos >= m_nEnd && !fill ())
          throw fatal ("The start tag of element '" + aName + "' is not terminated");
        c = m_aBuf[m_nPos];
        if (c == ' ' || c == '\t')
        {
          m_nPos++;
          bWS = true;
        }
        else
          if (c == '\n' || c == '\r')
          {
            read ();
            bWS = true;
          }
          else
            break;
      }
      if (c == '>')
      {
        m_nPos++;
        break;
      }
      if (c == '/')
      {
        m_nPos++;
        if (read () != '>')
          throw fatal ("The element type '" + aName + "' must be followed by '>' after '/'");
        bEmpty = true;
        break;
      }
      // an attribute needs white space before it (production [40])
      if (!bWS)
        throw fatal ("Element type '" + aName + "' must be followed by either attribute specifications, '>' or '/>'");
      final XmlName aAttrName = scanName ();
      if (aAttrName == null)
        throw fatal ("Element type '" + aName + "' must be followed by either attribute specifications, '>' or '/>' but found " + charDesc (c));
      skipWS ();
      if (read () != '=')
        throw fatal ("Attribute name '" + aAttrName + "' associated with element type '" + aName + "' must be followed by the '=' character");
      skipWS ();
      final int cQuote = read ();
      if (cQuote != '"' && cQuote != '\'')
        throw fatal ("Open quote is expected for attribute '" + aAttrName + "' associated with element type '" + aName + "'");
      final int nValStart = m_aAttrValues.m_nLen;
      _scanAttrValue ((char) cQuote);
      _addAttribute (aAttrName, nValStart, m_aAttrValues.m_nLen - nValStart, ATTR_SPECIFIED);
    }
    _checkDuplicateAttributes (aName);

    DtdElementDecl aDecl = null;
    if (m_aDtd != null)
    {
      aDecl = m_aDtd.getElement (aName);
      // before the namespace processing: a defaulted attribute may be a namespace declaration
      if (aDecl != null && aDecl.needsAttributeProcessing () || m_bValidating)
        _processAttributesWithDtd (aName, aDecl);
      else
        // no defaults and no tokenized types: the values stay as scanned, only the declarations
        // are attached for the attribute types
        if (aDecl != null)
          for (int i = 0; i < m_nAttrCount; i++)
            m_aAttrDecls[i] = aDecl.getAttribute (m_aAttrNames[i]);
    }
    if (m_bValidating)
    {
      if (!m_bRootSeen)
      {
        if (m_aDtd == null)
          error ("Document is invalid: no grammar found");
        else
          if (m_aDtd.getName () != aName)
            error ("The document type declaration's root element type '" +
                   m_aDtd.getName () +
                   "' does not match the root element '" +
                   aName +
                   "' (Root Element Type)");
      }
      // before the push, while the parent is still the top of the element stack
      if (m_aDtd != null)
        _validateChildElement (aName, aDecl);
    }
    m_bRootSeen = true;
    // pushed before the namespace processing, which binds into the new element's scope
    _pushElement (aName, aDecl, m_nNsCount);
    if (m_bNamespaceAware)
      _processNamespaces (aName);
    else
      m_aElemURIs[m_nDepth - 1] = "";
    m_nLastAttrCount = m_nAttrCount;
    m_bPendingEmptyEnd = bEmpty;
    return START_ELEMENT;
  }

  private int _scanEndTag () throws IOException, SAXException
  {
    final XmlName aExpected = m_aElemNames[m_nDepth - 1];
    final char [] aExp = aExpected.m_aChars;
    final int nLen = aExp.length;
    // fast path: the name followed by '>', compared with the open element's characters, so no
    // symbol table lookup is needed. The '>' check makes sure the name does not just start with the
    // expected one
    if (ensure (nLen + 1))
    {
      final char [] aBuf = m_aBuf;
      final int nPos = m_nPos;
      int i = 0;
      while (i < nLen && aBuf[nPos + i] == aExp[i])
        i++;
      if (i == nLen && aBuf[nPos + nLen] == '>')
      {
        m_nPos = nPos + nLen + 1;
        return _endElement ();
      }
    }
    final XmlName aName = scanName ();
    if (aName == null)
      throw fatal ("A name is expected in the end tag");
    if (aName != aExpected)
      throw fatal ("The element type '" + aExpected + "' must be terminated by the matching end-tag '</" + aExpected + ">'");
    skipWS ();
    if (read () != '>')
      throw fatal ("The end-tag for element type '" + aExpected + "' must end with a '>' delimiter");
    return _endElement ();
  }

  private int _endElement () throws SAXException
  {
    // logical and physical structures must nest (section 4.3.2)
    if (m_aElemFrames[m_nDepth - 1] != m_aFrame)
      throw fatal ("The element '" + m_aElemNames[m_nDepth - 1] + "' must start and end within the same entity");
    if (m_bValidating)
      _validateEndElement ();
    m_bPendingPop = true;
    return END_ELEMENT;
  }

  /**
   * @return The stop table of content in an XML 1.1 document: for literal text read from an entity
   *         or for the replacement text of an internal entity. In a method of its own, so that
   *         {@link Xml11Chars} is only loaded for XML 1.1 documents.
   */
  private byte @NonNull [] _getXml11TextStop ()
  {
    return m_aFrame.m_aReader != null ? Xml11Chars.TEXT_STOP : Xml11Chars.TEXT_STOP_REPLACEMENT;
  }

  /**
   * @return The stop table of attribute values in an XML 1.1 document, as
   *         {@link #_getXml11TextStop()}.
   */
  private byte @NonNull [] _getXml11AttrStop ()
  {
    return m_aFrame.m_aReader != null ? Xml11Chars.ATTR_STOP : Xml11Chars.ATTR_STOP_REPLACEMENT;
  }

  /**
   * Scans character data in content.
   *
   * @return <code>true</code> if a CHARACTERS token was produced, <code>false</code> if the current
   *         position is at markup or at the end of the entity.
   */
  private boolean _scanText () throws IOException, SAXException
  {
    // the frame does not change within this method
    final byte [] aStop = m_bXml11 ? _getXml11TextStop () : XmlChars.TEXT_STOP;
    while (true)
    {
      final char [] aBuf = m_aBuf;
      final int nEnd = m_nEnd;
      final int nStart = m_nPos;
      // line ends are normalised only in entities read from a reader: the replacement text of an
      // internal entity was normalised when its literal was read (a CR in it comes from a character
      // reference and stays), and its array must never be modified
      final boolean bNormEOL = m_aFrame.m_aReader != null;
      final boolean bEOF = m_aFrame.m_bEOF;
      int nPos = nStart;
      // write index once CR LF was shortened to LF: from then on the text is compacted in place
      // (-1: no compaction yet, the text is the unchanged buffer range)
      int nW = -1;
      // the line position in locals for the hot loop, written back before returning or throwing
      int nLine = m_nLine;
      int nLineStart = m_nLineStart;
      // a CR or ']' at the end of the buffer needs the next characters (LF, "]>") to be decided
      boolean bNeedMore = false;
      loop: while (true)
      {
        // the hot loop: one table lookup per character
        if (nW < 0)
        {
          while (nPos < nEnd && aStop[aBuf[nPos]] == 0)
            nPos++;
        }
        else
        {
          while (nPos < nEnd)
          {
            final char c = aBuf[nPos];
            if (aStop[c] != 0)
              break;
            aBuf[nW++] = c;
            nPos++;
          }
        }
        if (nPos >= nEnd)
          break;
        final char c = aBuf[nPos];
        switch (c)
        {
          case '<':
          case '&':
            break loop;
          case '\n':
            nLine++;
            nLineStart = nPos + 1;
            if (nW >= 0)
              aBuf[nW++] = c;
            nPos++;
            continue;
          case '\r':
            if (!bNormEOL)
            {
              if (nW >= 0)
                aBuf[nW++] = c;
              nPos++;
              continue;
            }
            if (nPos + 1 >= nEnd && !bEOF)
            {
              bNeedMore = true;
              break loop;
            }
            if (nW < 0)
              nW = nPos;
            aBuf[nW++] = '\n';
            nPos++;
            if (nPos < nEnd && aBuf[nPos] == '\n')
              nPos++;
            nLine++;
            nLineStart = nPos;
            continue;
          case ']':
            if (nPos + 2 >= nEnd && !bEOF)
            {
              bNeedMore = true;
              break loop;
            }
            if (nPos + 2 < nEnd && aBuf[nPos + 1] == ']' && aBuf[nPos + 2] == '>')
            {
              // section 2.4; the position is written back for the error location
              m_nPos = nPos;
              m_nLine = nLine;
              m_nLineStart = nLineStart;
              throw fatal ("The character sequence ']]>' must not appear in content unless used to mark the end of a CDATA section");
            }
            if (nW >= 0)
              aBuf[nW++] = c;
            nPos++;
            continue;
          default:
            // the stop table also stops at every surrogate, as only a high surrogate followed by
            // a low one is allowed; everything else that ends up here is not an XML character
            if (c >= 0xD800 && c <= 0xDBFF)
            {
              if (nPos + 1 >= nEnd)
              {
                if (!bEOF)
                {
                  bNeedMore = true;
                  break loop;
                }
                m_nPos = nPos;
                throw fatal ("Invalid surrogate pair at the end of the input");
              }
              final char c2 = aBuf[nPos + 1];
              if (c2 < 0xDC00 || c2 > 0xDFFF)
              {
                m_nPos = nPos;
                throw fatal ("Invalid surrogate pair (" + charDesc (c) + " followed by " + charDesc (c2) + ")");
              }
              if (nW >= 0)
              {
                aBuf[nW++] = c;
                aBuf[nW++] = c2;
              }
              nPos += 2;
              continue;
            }
            m_nPos = nPos;
            m_nLine = nLine;
            m_nLineStart = nLineStart;
            throw fatal ("An invalid XML character (Unicode: " + charDesc (c) + ") was found in the element content of the document");
        }
      }
      m_nPos = nPos;
      m_nLine = nLine;
      m_nLineStart = nLineStart;
      final int nLen = (nW >= 0 ? nW : nPos) - nStart;
      // zero copy: the token is a range of the input buffer, valid until the next fill, i.e.
      // until the next call of next (). Text read so far is handed out before the buffer is
      // refilled, so one text node may come as several CHARACTERS tokens
      if (nLen > 0)
      {
        m_aTextBuf = aBuf;
        m_nTextStart = nStart;
        m_nTextLen = nLen;
        return true;
      }
      // at '<' or '&'
      if (nPos < nEnd && !bNeedMore)
        return false;
      // fill keeps the characters from m_nPos, so a pending CR or ']' is scanned again with more
      // input; if the entity is over, the next pass sees bEOF and decides without lookahead
      if (!fill () && !bNeedMore)
        return false;
    }
  }

  /**
   * @param c
   *        A character of a CDATA section in an XML 1.1 document that the fast check stopped at:
   *        not ASCII or a control character, not a surrogate, not #xFFFE or #xFFFF
   * @param bLiteral
   *        <code>true</code> for text read from an entity, <code>false</code> for the replacement
   *        text of an internal entity
   * @return <code>true</code> if it is allowed
   */
  private static boolean _isXml11CDataChar (final char c, final boolean bLiteral)
  {
    if (c >= 0xA0)
      return c < 0xD800;
    // the restricted characters only in replacement text, where every character but #x0 can only
    // come from a character reference
    return !bLiteral && c != 0;
  }

  /**
   * Scans a chunk of a CDATA section.
   *
   * @return <code>true</code> if a chunk was produced, <code>false</code> if the end of the section
   *         was consumed.
   */
  private boolean _scanCDataChunk () throws IOException, SAXException
  {
    while (true)
    {
      final char [] aBuf = m_aBuf;
      final int nEnd = m_nEnd;
      final int nStart = m_nPos;
      final boolean bNormEOL = m_aFrame.m_aReader != null;
      final boolean bEOF = m_aFrame.m_bEOF;
      int nPos = nStart;
      int nW = -1;
      boolean bNeedMore = false;
      boolean bAtEnd = false;
      // XML 1.1: the fast check also stops at the restricted characters #x7F-#x9F, i.e. at
      // everything but ASCII
      final int nFastEnd = m_bXml11 ? 0x7F : 0xD800;
      // the same scheme as _scanText, but '<' and '&' are plain characters here and only "]]>"
      // ends the section
      loop: while (nPos < nEnd)
      {
        final char c = aBuf[nPos];
        if (c >= 0x20 && c < nFastEnd && c != ']')
        {
          if (nW >= 0)
            aBuf[nW++] = c;
          nPos++;
          continue;
        }
        switch (c)
        {
          case ']':
            if (nPos + 2 >= nEnd && !bEOF)
            {
              bNeedMore = true;
              break loop;
            }
            if (nPos + 2 < nEnd && aBuf[nPos + 1] == ']' && aBuf[nPos + 2] == '>')
            {
              bAtEnd = true;
              break loop;
            }
            if (nW >= 0)
              aBuf[nW++] = c;
            nPos++;
            continue;
          case '\n':
            m_nLine++;
            m_nLineStart = nPos + 1;
            if (nW >= 0)
              aBuf[nW++] = c;
            nPos++;
            continue;
          case '\t':
            if (nW >= 0)
              aBuf[nW++] = c;
            nPos++;
            continue;
          case '\r':
            if (!bNormEOL)
            {
              if (nW >= 0)
                aBuf[nW++] = c;
              nPos++;
              continue;
            }
            if (nPos + 1 >= nEnd && !bEOF)
            {
              bNeedMore = true;
              break loop;
            }
            if (nW < 0)
              nW = nPos;
            aBuf[nW++] = '\n';
            nPos++;
            if (nPos < nEnd && aBuf[nPos] == '\n')
              nPos++;
            m_nLine++;
            m_nLineStart = nPos;
            continue;
          default:
            if ((c >= 0xE000 && c < 0xFFFE) || (m_bXml11 && _isXml11CDataChar (c, bNormEOL)))
            {
              if (nW >= 0)
                aBuf[nW++] = c;
              nPos++;
              continue;
            }
            if (c >= 0xD800 && c <= 0xDBFF)
            {
              if (nPos + 1 >= nEnd && !bEOF)
              {
                bNeedMore = true;
                break loop;
              }
              if (nPos + 1 < nEnd && aBuf[nPos + 1] >= 0xDC00 && aBuf[nPos + 1] <= 0xDFFF)
              {
                if (nW >= 0)
                {
                  aBuf[nW++] = c;
                  aBuf[nW++] = aBuf[nPos + 1];
                }
                nPos += 2;
                continue;
              }
            }
            m_nPos = nPos;
            throw fatal ("An invalid XML character (Unicode: " + charDesc (c) + ") was found in the CDATA section");
        }
      }
      m_nPos = nPos;
      final int nLen = (nW >= 0 ? nW : nPos) - nStart;
      if (nLen > 0)
      {
        m_aTextBuf = aBuf;
        m_nTextStart = nStart;
        m_nTextLen = nLen;
        return true;
      }
      // the text before "]]>" was handed out first; now consume the delimiter
      if (bAtEnd)
      {
        m_nPos += 3;
        return false;
      }
      if (!fill () && !bNeedMore)
        throw fatal ("The CDATA section is not terminated");
    }
  }

  private int _setRefText (final int nCP)
  {
    m_aTextBuf = m_aRefChars;
    m_nTextStart = 0;
    if (nCP < 0x10000)
    {
      m_aRefChars[0] = (char) nCP;
      m_nTextLen = 1;
    }
    else
    {
      m_aRefChars[0] = Character.highSurrogate (nCP);
      m_aRefChars[1] = Character.lowSurrogate (nCP);
      m_nTextLen = 2;
    }
    return CHARACTERS;
  }

  /**
   * Handles a reference in content (after the '&amp;').
   *
   * @return The token, or 0 if an entity was entered without a token
   */
  private int _scanReferenceInContent () throws IOException, SAXException
  {
    if (peek () == '#')
    {
      m_nPos++;
      _setRefText (scanCharRefAfterHash ());
      _checkText (true);
      return CHARACTERS;
    }
    final XmlName aName = scanName ();
    if (aName == null)
      throw fatal ("The entity name must immediately follow the '&' in the entity reference");
    if (read () != ';')
      throw fatal ("The reference to entity '" + aName + "' must end with the ';' delimiter");
    final int nPredef = getPredefinedEntityChar (aName);
    if (nPredef >= 0)
    {
      _setRefText (nPredef);
      _checkText (true);
      // START_ENTITY now, the character and END_ENTITY on the next calls (m_nPendingPredefined);
      // the text set above stays in m_aRefChars until then
      if (m_bReportPredefined)
      {
        m_sEntityName = aName.getQName ();
        m_nPendingPredefined = 1;
        return START_ENTITY;
      }
      return CHARACTERS;
    }
    final String sName = aName.getQName ();
    final DtdEntityDecl aEntity = m_aDtd == null ? null : m_aDtd.getGeneralEntity (sName);
    if (aEntity == null || (m_nStandalone == 1 && aEntity.isExternalDecl ()))
    {
      // section 4.1: without external DTD parts, or with standalone="yes", an undeclared entity
      // violates the WFC Entity Declared (fatal); otherwise the declaration might be in parts that
      // were not read, so it is only the VC Entity Declared and the reference is skipped
      final String sMsg = "The entity '" + sName + "' was referenced, but not declared";
      if (m_aDtd == null || !m_aDtd.hasExternalParts () || m_nStandalone == 1)
        throw fatal (sMsg);
      vc (sMsg);
      m_sEntityName = sName;
      return SKIPPED_ENTITY;
    }
    if (aEntity.isUnparsed ())
      throw fatal ("The unparsed entity '" + sName + "' must not be referenced in content");
    if (aEntity.isInUse ())
      throw fatal ("Recursive reference to entity '" + sName + "'");
    _checkEmptyContent ("a reference to entity '" + sName + "'");
    final InputFrame aFrame;
    if (aEntity.isExternal ())
    {
      // a validating parser must read external entities; only a non-validating one may skip them
      if (!m_bValidating && !m_aSettings.isExternalGeneralEntities ())
      {
        m_sEntityName = sName;
        return SKIPPED_ENTITY;
      }
      countExpansion (aEntity, 0);
      aFrame = openExternal (sName, aEntity.getPublicID (), aEntity.getSystemID (), aEntity.getBaseURI ());
      aFrame.m_aEntity = aEntity;
      aFrame.m_sReportName = sName;
      aFrame.m_nElementDepth = m_nDepth;
      pushFrame (aFrame);
      scanXmlDeclIfPresent (true, aFrame);
    }
    else
    {
      countExpansion (aEntity, aEntity.getValue ().length);
      // a frame without reader: the replacement text is scanned in place from the entity's array
      aFrame = createInternalFrame (aEntity, sName);
      aFrame.m_nElementDepth = m_nDepth;
      pushFrame (aFrame);
    }
    if (m_bReportEntities)
    {
      aFrame.m_bReported = true;
      m_sEntityName = sName;
      return START_ENTITY;
    }
    // the caller goes on scanning in the new frame
    return 0;
  }

  private int _nextContent () throws IOException, SAXException
  {
    while (true)
    {
      if (m_nPos >= m_nEnd && !fill ())
      {
        final InputFrame aFrame = m_aFrame;
        if (aFrame.m_aEntity != null)
        {
          // the end of an entity's replacement text: every element started in it must be closed
          // (section 4.3.2); then continue in the entity that referenced it
          if (m_nDepth != aFrame.m_nElementDepth)
            throw fatal ("The replacement text of entity '" +
                         aFrame.m_aEntity.getName () +
                         "' is not well-formed: element '" +
                         m_aElemNames[m_nDepth - 1] +
                         "' is not closed within the entity");
          popFrame ();
          if (aFrame.m_bReported)
          {
            m_sEntityName = aFrame.m_sReportName;
            return END_ENTITY;
          }
          continue;
        }
        throw fatal ("XML document structures must start and end within the same entity (element '" +
                     m_aElemNames[m_nDepth - 1] +
                     "' is not closed)");
      }
      final char c = m_aBuf[m_nPos];
      if (c == '<')
      {
        if (!ensure (2))
          throw fatal ("Incomplete markup at the end of the entity");
        final char c1 = m_aBuf[m_nPos + 1];
        if (c1 == '/')
        {
          m_nPos += 2;
          return _scanEndTag ();
        }
        if (c1 == '!')
        {
          if (lookingAt ("<!--"))
          {
            m_nPos += 4;
            scanCommentBody ();
            _checkEmptyContent ("a comment");
            // the comment text is in the token buffer, not in the input buffer
            m_aTextBuf = m_aTok;
            m_nTextStart = 0;
            m_nTextLen = m_nTokLen;
            return COMMENT;
          }
          if (lookingAt ("<![CDATA["))
          {
            m_nPos += 9;
            m_nState = S_CDATA;
            _checkEmptyContent ("a CDATA section");
            if (m_bReportCData)
              return START_CDATA;
            final int nToken = _nextCData ();
            if (nToken != 0)
              return nToken;
            continue;
          }
          throw fatal ("The markup in content must be a comment, a CDATA section or an element");
        }
        if (c1 == '?')
        {
          m_nPos += 2;
          m_aPITarget = scanPI ();
          _checkEmptyContent ("a processing instruction");
          return PROCESSING_INSTRUCTION;
        }
        m_nPos++;
        return _scanStartTag ();
      }
      if (c == '&')
      {
        m_nPos++;
        final int nToken = _scanReferenceInContent ();
        if (nToken != 0)
          return nToken;
        continue;
      }
      if (_scanText ())
      {
        _checkText (false);
        return CHARACTERS;
      }
    }
  }

  /**
   * @return The next token in a CDATA section, or 0 if the section ended without a token
   */
  private int _nextCData () throws IOException, SAXException
  {
    if (_scanCDataChunk ())
    {
      _checkText (true);
      return CHARACTERS;
    }
    m_nState = S_CONTENT;
    return m_bReportCData ? END_CDATA : 0;
  }

  private int _nextOutside () throws IOException, SAXException
  {
    while (true)
    {
      skipWS ();
      final int c = peek ();
      if (c < 0)
      {
        if (m_nState == S_PROLOG)
          throw fatal ("Premature end of file: the document has no root element");
        m_nState = S_END;
        if (m_bValidating)
          _validateEndDocument ();
        return END_DOCUMENT;
      }
      if (c != '<')
        throw fatal (m_nState == S_PROLOG ? "Content is not allowed in prolog"
                                          : "Content is not allowed in trailing section");
      if (!ensure (2))
        throw fatal ("Incomplete markup at the end of the document");
      final char c1 = m_aBuf[m_nPos + 1];
      if (c1 == '?')
      {
        m_nPos += 2;
        m_aPITarget = scanPI ();
        return PROCESSING_INSTRUCTION;
      }
      if (c1 == '!')
      {
        if (lookingAt ("<!--"))
        {
          m_nPos += 4;
          scanCommentBody ();
          m_aTextBuf = m_aTok;
          m_nTextStart = 0;
          m_nTextLen = m_nTokLen;
          return COMMENT;
        }
        if (lookingAt ("<!DOCTYPE"))
        {
          if (m_nState != S_PROLOG || m_bSeenDoctype)
            throw fatal ("The document type declaration must come before the root element and occur only once");
          m_bSeenDoctype = true;
          m_nPos += 9;
          scanDoctypeDecl ();
          return DOCTYPE;
        }
        throw fatal ("The markup in the document preceding the root element must be well-formed");
      }
      if (m_nState == S_EPILOG)
        throw fatal ("The markup in the document following the root element must be well-formed (only one root element is allowed)");
      m_nPos++;
      m_nState = S_CONTENT;
      return _scanStartTag ();
    }
  }

  /**
   * @return The next token. After {@link #END_DOCUMENT} it keeps returning {@link #END_DOCUMENT}.
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on a fatal error, or from the error handler
   */
  public int next () throws IOException, SAXException
  {
    // first the tokens already decided by the previous call, then the state of the document
    if (m_nPendingPredefined != 0)
    {
      if (m_nPendingPredefined == 1)
      {
        m_nPendingPredefined = 2;
        return CHARACTERS;
      }
      m_nPendingPredefined = 0;
      return END_ENTITY;
    }
    if (m_bPendingPop)
      _popElement ();
    if (m_bPendingEmptyEnd)
    {
      m_bPendingEmptyEnd = false;
      if (m_bValidating)
        _validateEndElement ();
      m_bPendingPop = true;
      return END_ELEMENT;
    }
    switch (m_nState)
    {
      case S_CONTENT:
        return _nextContent ();
      case S_CDATA:
      {
        final int nToken = _nextCData ();
        return nToken != 0 ? nToken : _nextContent ();
      }
      case S_END:
        return END_DOCUMENT;
      default:
        return _nextOutside ();
    }
  }
}
