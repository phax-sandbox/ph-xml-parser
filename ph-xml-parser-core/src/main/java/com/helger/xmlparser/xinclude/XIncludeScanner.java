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
package com.helger.xmlparser.xinclude;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLConnection;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.util.Arrays;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import com.helger.annotation.WillCloseWhenClosed;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dtd.DtdAttributeDecl;
import com.helger.xmlparser.dtd.EDtdAttributeType;
import com.helger.xmlparser.io.XmlEncodingDetector;
import com.helger.xmlparser.parser.SymbolTable;
import com.helger.xmlparser.parser.UriHelper;
import com.helger.xmlparser.parser.XmlChars;
import com.helger.xmlparser.parser.XmlName;
import com.helger.xmlparser.parser.XmlParserSettings;
import com.helger.xmlparser.parser.XmlScanner;

/**
 * A pull scanner with XInclude 1.0 (Second Edition) processing: the <code>xi:include</code>
 * elements of the namespace {@value #XINCLUDE_NS_URI} are replaced by what they include, so that
 * the consumers of {@link XmlScanner} (SAX, both DOMs) see the result of the inclusion without any
 * change of their own.
 * <p>
 * Design: the scanner reads its own document with the inherited {@link XmlScanner#next()}. An
 * included XML document is read by a child scanner of this class (so that its own
 * <code>xi:include</code> elements are processed recursively) and its tokens are handed out as the
 * tokens of this scanner; all accessors forward to the scanner the current token comes from. The
 * child shares the symbol tables, so names and namespace URIs keep comparing by identity. Text
 * includes are read completely and handed out as one character token.
 * <p>
 * Streaming has its limits: an <code>xpointer</code> is evaluated on the included document while it
 * is read, so only the shorthand pointer and the <code>element()</code> scheme are supported (the
 * <code>xpointer()</code> scheme is skipped, which makes the include a resource error). A reference
 * to the including document itself re-reads that document from its system ID.
 * <p>
 * Never create this class where XInclude is off: as long as it is not loaded, the accessors of
 * {@link XmlScanner} have a single implementation and stay cheap.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class XIncludeScanner extends XmlScanner
{
  /** The XInclude 1.0 namespace */
  public static final String XINCLUDE_NS_URI = "http://www.w3.org/2001/XInclude";

  // the scanner the current token comes from
  private static final int SRC_SELF = 0;
  private static final int SRC_CHILD = 1;
  private static final int SRC_TEXT = 2;
  // returned by _nextFromChild when the child has ended
  private static final int NO_TOKEN = -1;

  /** An <code>xi:include</code> element of the own document whose end has not yet been read */
  @NotThreadSafe
  private static final class IncludeContext
  {
    // depth of the xi:include element in the own document
    private final int m_nDepth;
    // base URI and language of the include parent, for the fix-ups
    private final String m_sParentBase;
    private final String m_sParentLang;
    // the namespace bindings of the include parent: those of the own document below this count
    private final int m_nParentNsCount;
    // the fallback is used: a resource error happened
    private boolean m_bNeedFallback;
    // the reason of the resource error, for the fatal error if there is no fallback
    private String m_sResourceError;
    private int m_nFallbacks;
    // the content of the xi:fallback element is being handed out
    private boolean m_bInFallback;
    private int m_nFallbackDepth;

    IncludeContext (final int nDepth,
                    @Nullable final String sParentBase,
                    @Nullable final String sParentLang,
                    final int nParentNsCount)
    {
      m_nDepth = nDepth;
      m_sParentBase = sParentBase;
      m_sParentLang = sParentLang;
      m_nParentNsCount = nParentNsCount;
    }
  }

  // the scanner whose document includes this one; null for the document scanner
  private final XIncludeScanner m_aIncluder;
  // location and xpointer of this document, for the detection of inclusion loops
  private String m_sChainKey;
  private String m_sDocURI;
  private XmlName m_aXmlBaseName;
  private XmlName m_aXmlLangName;

  // per depth of the own document: base URI of the entity, base URI and language of the element
  private String [] m_aEntityBases = new String [32];
  private String [] m_aBases = new String [32];
  private String [] m_aLangs = new String [32];

  private IncludeContext [] m_aContexts = new IncludeContext [4];
  private int m_nContexts;
  // 2 per fallback being handed out: xi:include and xi:fallback are not part of the result
  private int m_nFallbackShift;

  private int m_nSource = SRC_SELF;

  // the include being processed (child or text)
  private IncludeContext m_aContext;
  private String m_sHref;
  private String m_sHrefBase;
  private String m_sLocation;
  private String m_sXPointer;
  private String m_sAccept;
  private String m_sAcceptLanguage;
  // the resource of a text include has an XML media type without charset
  private boolean m_bXmlMediaType;

  // XML include
  private XIncludeScanner m_aChild;
  private XPointer m_aPointer;
  private int m_nPartIndex;
  // element() evaluation: element counts per depth of the child, depth of the ID element (0 for a
  // child sequence from the document), number of matched steps
  private int [] m_aCounts = new int [32];
  private int m_nPartBase;
  private int m_nPartMatched;
  private boolean m_bPartDone;
  private boolean m_bMatched;
  // depth of the selected element in the child; 0 if none is selected
  private int m_nSelDepth;
  // depth of the result = depth in the child + this offset
  private int m_nDepthOffset;

  // text include
  private char [] m_aPendingText;
  private char [] m_aText;

  // the current include refers to the including document itself
  private boolean m_bSameDocument;

  // false while the includer evaluates its xpointer on this document as an intra-document
  // reference:
  // then the xpointer sees the source infoset (XInclude 4.2), and only the selected element is
  // processed. For any other document the xpointer sees the acquired infoset, which is the document
  // with its own inclusions done.
  private boolean m_bProcessing = true;
  // intra-document reference: the depth of the selected element in the own document (0 if none),
  // the depth shift that makes it the top element, and whether it is still being handed out
  private int m_nSelSourceDepth;
  private int m_nSelShift;
  private boolean m_bSelectionOpen;

  // elements at the document level of the result (document scanner only)
  private int m_nRootElements;

  // namespace declarations of the top element of an XML include (start and end token)
  private boolean m_bNsOverlay;
  private int m_nTopNsCount;
  private String [] m_aTopNsPrefixes = new String [8];
  private String [] m_aTopNsURIs = new String [8];

  // the attributes of the top element of an XML include, with the fix-ups
  private boolean m_bAttrOverlay;
  private int m_nOvAttrCount;
  private XmlName [] m_aOvNames = new XmlName [8];
  private String [] m_aOvURIs = new String [8];
  private String [] m_aOvValues = new String [8];
  private DtdAttributeDecl [] m_aOvDecls = new DtdAttributeDecl [8];
  private boolean [] m_aOvSpecified = new boolean [8];
  private boolean [] m_aOvNsDecl = new boolean [8];
  private int [] m_aOvStarts = new int [8];
  private char [] m_aOvChars = new char [64];

  private XIncludeScanner (@NonNull final XmlParserSettings aSettings,
                           @NonNull final SymbolTable aSymbols,
                           @Nullable final XIncludeScanner aIncluder)
  {
    super (aSettings, aSymbols);
    m_aIncluder = aIncluder;
  }

  private XIncludeScanner (@NonNull final XIncludeScanner aIncluder, @NonNull final String sChainKey)
  {
    super (aIncluder.getSettings (), aIncluder);
    m_aIncluder = aIncluder;
    m_sChainKey = sChainKey;
  }

  /**
   * Creates a scanner with XInclude processing. The return type is the base class on purpose: the
   * callers then do not refer to this class in a way that loads it before it is needed.
   *
   * @param aSettings
   *        The settings, with namespace processing on. May not be <code>null</code>.
   * @param aSymbols
   *        The symbol table for names. May not be <code>null</code>.
   * @return The new scanner. Never <code>null</code>.
   */
  @NonNull
  public static XmlScanner create (@NonNull final XmlParserSettings aSettings, @NonNull final SymbolTable aSymbols)
  {
    return new XIncludeScanner (aSettings, aSymbols, null);
  }

  private void _closeChild ()
  {
    if (m_aChild != null)
    {
      m_aChild.reset ();
      m_aChild = null;
    }
    // the accessors (and the locator of errors) must not forward to the closed child
    m_nSource = SRC_SELF;
  }

  @Override
  public void reset ()
  {
    _closeChild ();
    m_nContexts = 0;
    m_nFallbackShift = 0;
    m_nSource = SRC_SELF;
    m_aContext = null;
    m_aPointer = null;
    m_aPendingText = null;
    m_aText = null;
    m_nRootElements = 0;
    m_bProcessing = true;
    m_nSelSourceDepth = 0;
    m_nSelShift = 0;
    m_bSelectionOpen = false;
    m_bNsOverlay = false;
    m_bAttrOverlay = false;
    m_nOvAttrCount = 0;
    Arrays.fill (m_aOvValues, null);
    super.reset ();
  }

  @Override
  public void setInput (@NonNull final InputSource aSrc) throws IOException, SAXException
  {
    super.setInput (aSrc);
    // after the reset of super.setInput, which may have dropped the names of the symbol table
    final SymbolTable aSymbols = getSymbolTable ();
    m_aXmlBaseName = aSymbols.lookup ("xml:base");
    m_aXmlLangName = aSymbols.lookup ("xml:lang");
    m_sDocURI = super.getSystemId ();
    m_aEntityBases[0] = super.getCurrentBaseURI ();
    m_aBases[0] = m_aEntityBases[0];
    m_aLangs[0] = null;
    if (m_aIncluder == null)
      m_sChainKey = m_sDocURI + "#";
  }

  private static void _checkAcceptValue (@NonNull final XIncludeScanner aScanner,
                                         @Nullable final String sValue,
                                         @NonNull final String sAttr) throws SAXException
  {
    if (sValue != null)
      for (int i = 0; i < sValue.length (); i++)
      {
        final char c = sValue.charAt (i);
        // they become HTTP header values (XInclude 3.1)
        if (c < 0x20 || c > 0x7E)
          throw aScanner.fatal ("The value of the '" +
                                sAttr +
                                "' attribute of xi:include must only contain the characters #x20 to #x7E");
      }
  }

  private void _ensureDepth (final int nDepth)
  {
    if (nDepth >= m_aBases.length)
    {
      final int nNew = Math.max (nDepth + 1, m_aBases.length * 2);
      m_aEntityBases = Arrays.copyOf (m_aEntityBases, nNew);
      m_aBases = Arrays.copyOf (m_aBases, nNew);
      m_aLangs = Arrays.copyOf (m_aLangs, nNew);
    }
  }

  /**
   * Determines base URI and language of the element of the current start tag of the own document.
   */
  private void _pushBaseAndLang (final int nDepth)
  {
    _ensureDepth (nDepth);
    // an element read from another external entity has that entity's base URI
    final String sEntityBase = super.getCurrentBaseURI ();
    String sBase = sEntityBase != null && !sEntityBase.equals (m_aEntityBases[nDepth - 1]) ? sEntityBase
                                                                                           : m_aBases[nDepth - 1];
    String sLang = m_aLangs[nDepth - 1];
    final int nAttrs = super.getAttributeCount ();
    for (int i = 0; i < nAttrs; i++)
    {
      final XmlName aName = super.getAttributeName (i);
      if (aName == m_aXmlBaseName)
        sBase = UriHelper.resolve (super.getAttributeValue (i), sBase);
      else
        if (aName == m_aXmlLangName)
        {
          // xml:lang="" results in no language (XInclude 4.5.6)
          final String sValue = super.getAttributeValue (i);
          sLang = sValue.isEmpty () ? null : sValue;
        }
    }
    m_aEntityBases[nDepth] = sEntityBase;
    m_aBases[nDepth] = sBase;
    m_aLangs[nDepth] = sLang;
  }

  /**
   * @return The base URI of the element of the current start tag, as it is in the result
   */
  @Nullable
  private String _getResultBase ()
  {
    return m_nSource == SRC_CHILD ? m_aChild._getResultBase () : m_aBases[super.getDepth ()];
  }

  /**
   * @return The language of the element of the current start tag, as it is in the result
   */
  @Nullable
  private String _getResultLang ()
  {
    return m_nSource == SRC_CHILD ? m_aChild._getResultLang () : m_aLangs[super.getDepth ()];
  }

  /**
   * Looks up a prefix in the result at the include parent of the current include: the bindings of
   * the own document up to the include parent, then those of the including document.
   *
   * @return The namespace URI, "" for an unbound default namespace, <code>null</code> for an
   *         unbound prefix
   */
  @Nullable
  private String _lookupAtIncludeParent (@NonNull final String sPrefix)
  {
    for (int i = m_aContext.m_nParentNsCount - 1; i >= 0; i--)
      if (super.getNamespaceBindingPrefix (i) == sPrefix)
        return super.getNamespaceBindingURI (i);
    if (m_aIncluder != null)
      return m_aIncluder._lookupAtIncludeParent (sPrefix);
    if (sPrefix == "xml")
      return XML_NS_URI;
    return sPrefix.isEmpty () ? "" : null;
  }

  private void _addTopNs (@NonNull final String sPrefix, @Nullable final String sURI)
  {
    if (m_nTopNsCount == m_aTopNsPrefixes.length)
    {
      m_aTopNsPrefixes = Arrays.copyOf (m_aTopNsPrefixes, m_nTopNsCount * 2);
      m_aTopNsURIs = Arrays.copyOf (m_aTopNsURIs, m_nTopNsCount * 2);
    }
    m_aTopNsPrefixes[m_nTopNsCount] = sPrefix;
    m_aTopNsURIs[m_nTopNsCount] = sURI;
    m_nTopNsCount++;
  }

  private boolean _isTopNsPrefix (@NonNull final String sPrefix)
  {
    for (int i = 0; i < m_nTopNsCount; i++)
      if (m_aTopNsPrefixes[i] == sPrefix)
        return true;
    return false;
  }

  /**
   * The namespace declarations of the top element of an XML include: its own ones, and those it
   * inherits in the included document where they differ from the scope at the include parent (the
   * ancestors that declare them are not part of the result). An undeclared default namespace is
   * declared as "" if the include parent has one.
   *
   * @return The index of the first declaration that is not an attribute of the element
   */
  private int _computeTopNamespaces ()
  {
    final XIncludeScanner aChild = m_aChild;
    m_nTopNsCount = 0;
    final int nOwn = aChild.getNamespaceDeclCount ();
    for (int i = 0; i < nOwn; i++)
      _addTopNs (aChild.getNamespaceDeclPrefix (i), aChild.getNamespaceDeclURI (i));
    final int nFirstInherited = m_nTopNsCount;
    // from the innermost binding, so that the first one found per prefix is the one in scope
    for (int i = aChild.getNamespaceBindingCount () - 1; i >= 0; i--)
    {
      final String sPrefix = aChild.getNamespaceBindingPrefix (i);
      if (!_isTopNsPrefix (sPrefix))
      {
        final String sURI = aChild.getNamespaceBindingURI (i);
        if (!sURI.equals (_lookupAtIncludeParent (sPrefix)))
          _addTopNs (sPrefix, sURI);
        else
          // remember the prefix as handled, so that outer bindings of it are not looked at
          _addTopNs (sPrefix, null);
      }
    }
    // found from the innermost binding outwards, reported in document order
    for (int i = nFirstInherited, j = m_nTopNsCount - 1; i < j; i++, j--)
    {
      final String sPrefix = m_aTopNsPrefixes[i];
      m_aTopNsPrefixes[i] = m_aTopNsPrefixes[j];
      m_aTopNsPrefixes[j] = sPrefix;
      final String sURI = m_aTopNsURIs[i];
      m_aTopNsURIs[i] = m_aTopNsURIs[j];
      m_aTopNsURIs[j] = sURI;
    }
    if (!_isTopNsPrefix ("") && !_lookupAtIncludeParent ("").isEmpty ())
      _addTopNs ("", "");
    // drop the entries that only marked a prefix as handled
    int nOut = nFirstInherited;
    for (int i = nFirstInherited; i < m_nTopNsCount; i++)
      if (m_aTopNsURIs[i] != null)
      {
        m_aTopNsPrefixes[nOut] = m_aTopNsPrefixes[i];
        m_aTopNsURIs[nOut] = m_aTopNsURIs[i];
        nOut++;
      }
    m_nTopNsCount = nOut;
    return nFirstInherited;
  }

  private void _addOverlayAttr (@NonNull final XmlName aName,
                                @NonNull final String sURI,
                                @NonNull final String sValue,
                                final boolean bNsDecl)
  {
    final int i = m_nOvAttrCount;
    if (i == m_aOvNames.length)
    {
      final int nNew = i * 2;
      m_aOvNames = Arrays.copyOf (m_aOvNames, nNew);
      m_aOvURIs = Arrays.copyOf (m_aOvURIs, nNew);
      m_aOvValues = Arrays.copyOf (m_aOvValues, nNew);
      m_aOvDecls = Arrays.copyOf (m_aOvDecls, nNew);
      m_aOvSpecified = Arrays.copyOf (m_aOvSpecified, nNew);
      m_aOvNsDecl = Arrays.copyOf (m_aOvNsDecl, nNew);
      m_aOvStarts = Arrays.copyOf (m_aOvStarts, nNew + 1);
    }
    m_aOvNames[i] = aName;
    m_aOvURIs[i] = sURI;
    m_aOvValues[i] = sValue;
    m_aOvDecls[i] = null;
    m_aOvSpecified[i] = true;
    m_aOvNsDecl[i] = bNsDecl;
    m_nOvAttrCount++;
  }

  private int _findOverlayAttr (@NonNull final XmlName aName)
  {
    for (int i = 0; i < m_nOvAttrCount; i++)
      if (m_aOvNames[i] == aName)
        return i;
    return -1;
  }

  /**
   * Prepares the start tag of the top element of an XML include: namespace declarations, the
   * xml:base and xml:lang fix-ups (XInclude 4.5.5 and 4.5.6) and the namespace declaration
   * attributes the DOM needs.
   */
  private void _prepareTopStart ()
  {
    final XIncludeScanner aChild = m_aChild;
    final XmlParserSettings aSettings = getSettings ();
    final int nFirstInherited = _computeTopNamespaces ();
    m_bNsOverlay = true;

    // copy the attributes of the element
    m_nOvAttrCount = 0;
    final int nAttrs = aChild.getAttributeCount ();
    for (int i = 0; i < nAttrs; i++)
    {
      _addOverlayAttr (aChild.getAttributeName (i),
                       aChild.getAttributeURI (i),
                       aChild.getAttributeValue (i),
                       aChild.isAttributeNamespaceDecl (i));
      m_aOvDecls[i] = aChild.getAttributeDecl (i);
      m_aOvSpecified[i] = aChild.isAttributeSpecified (i);
    }
    boolean bChanged = false;
    if (aSettings.isReportNamespaceAttributes ())
    {
      final String sXmlnsURI = aSettings.isXmlnsURIs () ? XMLNS_NS_URI : "";
      for (int i = nFirstInherited; i < m_nTopNsCount; i++)
      {
        final String sPrefix = m_aTopNsPrefixes[i];
        final XmlName aName = getSymbolTable ().lookup (sPrefix.isEmpty () ? "xmlns" : "xmlns:" + sPrefix);
        _addOverlayAttr (aName, sXmlnsURI, m_aTopNsURIs[i], true);
        bChanged = true;
      }
    }
    if (aSettings.isXIncludeFixupBaseURIs ())
    {
      final String sBase = aChild._getResultBase ();
      final int nIndex = _findOverlayAttr (m_aXmlBaseName);
      if (sBase != null && (nIndex >= 0 || !sBase.equals (m_aContext.m_sParentBase)))
      {
        final String sValue = UriHelper.relativize (sBase, m_aContext.m_sParentBase);
        if (nIndex >= 0)
          m_aOvValues[nIndex] = sValue;
        else
          _addOverlayAttr (m_aXmlBaseName, XML_NS_URI, sValue, false);
        bChanged = true;
      }
    }
    if (aSettings.isXIncludeFixupLanguage () && _findOverlayAttr (m_aXmlLangName) < 0)
    {
      final String sLang = aChild._getResultLang ();
      final String sParentLang = m_aContext.m_sParentLang;
      // the language is compared case insensitively (XInclude 4.5.6 via RFC 3066)
      final boolean bSame = sLang == null ? sParentLang == null
                                          : sParentLang != null && sLang.equalsIgnoreCase (sParentLang);
      if (!bSame)
      {
        // "" undeclares an inherited language
        _addOverlayAttr (m_aXmlLangName, XML_NS_URI, sLang == null ? "" : sLang, false);
        bChanged = true;
      }
    }
    if (!bChanged)
      return;
    // all values in one buffer, as the accessors of the base class give them
    int nTotal = 0;
    for (int i = 0; i < m_nOvAttrCount; i++)
      nTotal += m_aOvValues[i].length ();
    if (m_aOvChars.length < nTotal)
      m_aOvChars = new char [Math.max (nTotal, m_aOvChars.length * 2)];
    int nPos = 0;
    for (int i = 0; i < m_nOvAttrCount; i++)
    {
      final String sValue = m_aOvValues[i];
      sValue.getChars (0, sValue.length (), m_aOvChars, nPos);
      m_aOvStarts[i] = nPos;
      nPos += sValue.length ();
    }
    m_bAttrOverlay = true;
  }

  /**
   * Starts the evaluation of the current pointer part on a newly opened child.
   */
  private void _startPart ()
  {
    Arrays.fill (m_aCounts, 0);
    final XPointer.Part aPart = m_aPointer.getParts ().get (m_nPartIndex);
    // an ID part starts when its element is found, a child sequence at the document
    m_nPartBase = aPart.getID () == null ? 0 : -1;
    m_nPartMatched = 0;
    m_bPartDone = false;
    m_bMatched = false;
    m_nSelDepth = 0;
  }

  private static boolean _hasID (@NonNull final XmlScanner aScanner, @NonNull final String sID)
  {
    final int nAttrs = aScanner.getAttributeCount ();
    for (int i = 0; i < nAttrs; i++)
    {
      final DtdAttributeDecl aDecl = aScanner.getAttributeDecl (i);
      final boolean bIsID = aDecl != null ? aDecl.getType () == EDtdAttributeType.ID
                                          : XML_NS_URI.equals (aScanner.getAttributeURI (i)) &&
                                            "id".equals (aScanner.getAttributeName (i).getLocalName ());
      if (bIsID && sID.equals (aScanner.getAttributeValue (i)))
        return true;
    }
    return false;
  }

  /**
   * Evaluates the current pointer part at a start tag of the child.
   *
   * @return <code>true</code> if the element is the one identified
   */
  private boolean _matchStart (final int nDepth)
  {
    if (nDepth + 1 >= m_aCounts.length)
      m_aCounts = Arrays.copyOf (m_aCounts, Math.max (nDepth + 2, m_aCounts.length * 2));
    m_aCounts[nDepth]++;
    m_aCounts[nDepth + 1] = 0;
    final XPointer.Part aPart = m_aPointer.getParts ().get (m_nPartIndex);
    final int nSequenceLength = aPart.getChildSequenceLength ();
    if (m_nPartBase < 0)
    {
      if (!_hasID (m_aChild, aPart.getID ()))
        return false;
      m_nPartBase = nDepth;
      return nSequenceLength == 0;
    }
    if (nDepth == m_nPartBase + m_nPartMatched + 1 && m_aCounts[nDepth] == aPart.getChildSequenceAt (m_nPartMatched))
    {
      m_nPartMatched++;
      return m_nPartMatched == nSequenceLength;
    }
    return false;
  }

  private void _matchEnd (final int nDepth)
  {
    if (m_nPartBase < 0 || nDepth > m_nPartBase + m_nPartMatched)
      return;
    if (nDepth == m_nPartBase && m_nPartBase > 0)
    {
      // the element with the ID ended without a match: IDs are unique, there is no other
      m_bPartDone = true;
      return;
    }
    m_nPartMatched = nDepth - m_nPartBase - 1;
  }

  /**
   * Resolves and opens the resource of the current include.
   *
   * @return The input source with a stream. Never <code>null</code>.
   */
  @NonNull
  private InputSource _openResource (final boolean bText) throws IOException, SAXException
  {
    m_bXmlMediaType = false;
    final String sAbsolute = UriHelper.resolve (m_sHref, m_sHrefBase);
    InputSource aSrc = resolveByEntityResolver (null, null, m_sHref, m_sHrefBase, sAbsolute);
    if (aSrc == null)
    {
      // Unlike the JDK, accessExternalDTD also restricts what XInclude opens itself (not what the
      // resolver supplies, as for entities). A denied access is a resource error, so the fallback
      // applies.
      if (!UriHelper.isAccessAllowed (sAbsolute, getSettings ().getAccessExternalDtd ()))
        throw new IOException ("External access to '" +
                               sAbsolute +
                               "' is not allowed due to the restriction set by the accessExternalDTD property");
      aSrc = new InputSource (sAbsolute);
    }
    else
      if (aSrc.getCharacterStream () != null || aSrc.getByteStream () != null)
        return aSrc;
    final String sURL = aSrc.getSystemId ();
    final URLConnection aConn;
    try
    {
      aConn = new URI (sURL).toURL ().openConnection ();
    }
    catch (final URISyntaxException | IllegalArgumentException ex)
    {
      throw new IOException ("Invalid URI '" + sURL + "'", ex);
    }
    if (aConn instanceof final HttpURLConnection aHttp)
    {
      // XInclude 4.1.1: accept and accept-language become the HTTP request headers
      if (m_sAccept != null)
        aHttp.setRequestProperty ("Accept", m_sAccept);
      if (m_sAcceptLanguage != null)
        aHttp.setRequestProperty ("Accept-Language", m_sAcceptLanguage);
    }
    final InputStream aIS = aConn.getInputStream ();
    aSrc.setByteStream (aIS);
    final String sContentType = aConn.getContentType ();
    if (sContentType != null)
    {
      final String sLower = sContentType.toLowerCase (Locale.ROOT);
      final int nCharset = sLower.indexOf ("charset=");
      if (nCharset >= 0)
      {
        String sCharset = sContentType.substring (nCharset + 8).trim ();
        final int nEnd = sCharset.indexOf (';');
        if (nEnd >= 0)
          sCharset = sCharset.substring (0, nEnd).trim ();
        if (sCharset.length () > 1 && sCharset.charAt (0) == '"' && sCharset.endsWith ("\""))
          sCharset = sCharset.substring (1, sCharset.length () - 1);
        aSrc.setEncoding (sCharset);
      }
      else
        if (bText)
        {
          // XInclude 4.3: an XML media type means the encoding rules of XML
          final int nParam = sLower.indexOf (';');
          final String sMediaType = (nParam >= 0 ? sLower.substring (0, nParam) : sLower).trim ();
          if (sMediaType.equals ("text/xml") ||
              sMediaType.equals ("application/xml") ||
              (sMediaType.startsWith ("text/") || sMediaType.startsWith ("application/")) &&
                                                       sMediaType.endsWith ("+xml"))
            m_bXmlMediaType = true;
        }
    }
    return aSrc;
  }

  private void _resourceError (@NonNull final String sReason) throws SAXException
  {
    // XInclude 4.4: a resource error may be reported as a warning; the fallback is used instead
    warning ("Resource error for xi:include of '" + m_sLocation + "' (" + sReason + "): using the fallback");
    m_aContext.m_bNeedFallback = true;
    m_aContext.m_sResourceError = sReason;
  }

  /**
   * Opens the child for the current include and the current pointer part.
   */
  private void _openChild () throws SAXException
  {
    final XIncludeScanner aChild = new XIncludeScanner (this,
                                                        m_sLocation + "#" + (m_sXPointer == null ? "" : m_sXPointer));
    aChild.setErrorHandler (getErrorHandler ());
    try
    {
      aChild.setInput (_openResource (false));
    }
    catch (final IOException ex)
    {
      aChild.reset ();
      _resourceError (ex.getMessage () == null ? ex.toString () : ex.getMessage ());
      return;
    }
    m_aChild = aChild;
    // an intra-document reference is evaluated on the source infoset of the document
    aChild.m_bProcessing = !m_bSameDocument;
    // the document element of the child takes the place of the xi:include element
    m_nDepthOffset = m_aContext.m_nDepth - m_nFallbackShift - m_nSelShift - 1;
    if (m_aPointer != null)
      _startPart ();
  }

  private void _includeXml () throws SAXException
  {
    if (m_sXPointer != null)
    {
      m_aPointer = XPointer.parse (m_sXPointer);
      if (m_aPointer == null)
      {
        _resourceError ("the xpointer '" + m_sXPointer + "' is not syntactically valid");
        return;
      }
      for (final String sScheme : m_aPointer.getUnsupportedSchemes ())
        warning ("The XPointer scheme '" + sScheme + "' is not supported");
      if (m_aPointer.getParts ().isEmpty ())
      {
        _resourceError ("the xpointer '" + m_sXPointer + "' has no part of a supported scheme");
        return;
      }
      m_nPartIndex = 0;
    }
    else
      m_aPointer = null;
    // XInclude 4.1: including a location and xpointer again within the inclusion chain is a loop
    final String sKey = m_sLocation + "#" + (m_sXPointer == null ? "" : m_sXPointer);
    for (XIncludeScanner aScanner = this; aScanner != null; aScanner = aScanner.m_aIncluder)
      if (sKey.equals (aScanner.m_sChainKey))
        throw fatal ("Inclusion loop: '" +
                     m_sLocation +
                     "'" +
                     (m_sXPointer == null ? "" : " with the xpointer '" + m_sXPointer + "'") +
                     " is already being included");
    _openChild ();
  }

  @NonNull
  private static Charset _getCharset (@NonNull final String sName) throws IOException
  {
    try
    {
      return Charset.forName (sName);
    }
    catch (final IllegalCharsetNameException | UnsupportedCharsetException ex)
    {
      throw new IOException ("Unsupported encoding '" + sName + "'", ex);
    }
  }

  @NonNull
  private static Reader _newDecodingReader (@NonNull @WillCloseWhenClosed final InputStream aIS, @NonNull final Charset aCharset)
  {
    // malformed input is an error, not a replacement character
    final CharsetDecoder aDecoder = aCharset.newDecoder ()
                                            .onMalformedInput (CodingErrorAction.REPORT)
                                            .onUnmappableCharacter (CodingErrorAction.REPORT);
    return new InputStreamReader (aIS, aDecoder);
  }

  private static boolean _isFixedByteOrder (@NonNull final Charset aCharset)
  {
    final String sName = aCharset.name ();
    return sName.equals ("UTF-16LE") ||
           sName.equals ("UTF-16BE") ||
           sName.equals ("UTF-32LE") ||
           sName.equals ("UTF-32BE");
  }

  private void _includeText (@Nullable final String sEncoding) throws SAXException
  {
    final StringBuilder aSB = new StringBuilder ();
    // XInclude 4.3: U+FEFF is a byte order mark in UTF-8, UTF-16 and UTF-32, but a character in the
    // encodings with a fixed byte order
    boolean bBomIsChar = false;
    try
    {
      final InputSource aSrc = _openResource (true);
      Reader aReader = aSrc.getCharacterStream ();
      final InputStream aIS = aSrc.getByteStream ();
      // XInclude 4.3: external encoding information, XML rules for XML media types, the encoding
      // attribute, UTF-8
      if (aReader == null)
        if (aSrc.getEncoding () != null)
        {
          final Charset aCharset = _getCharset (aSrc.getEncoding ());
          bBomIsChar = _isFixedByteOrder (aCharset);
          aReader = _newDecodingReader (aIS, aCharset);
        }
        else
          if (m_bXmlMediaType)
          {
            final XmlEncodingDetector.Result aRes = XmlEncodingDetector.detect (aIS, null, new byte [512]);
            if (aRes.getError () != null)
              throw new IOException (aRes.getError ());
            aReader = aRes.getReader ();
          }
          else
          {
            final Charset aCharset = sEncoding != null ? _getCharset (sEncoding) : StandardCharsets.UTF_8;
            bBomIsChar = _isFixedByteOrder (aCharset);
            aReader = _newDecodingReader (aIS, aCharset);
          }
      try (final Reader aR = aReader)
      {
        final char [] aBuf = new char [4096];
        int n;
        while ((n = aR.read (aBuf)) >= 0)
          aSB.append (aBuf, 0, n);
      }
    }
    catch (final IOException ex)
    {
      _resourceError (ex.getMessage () == null ? ex.toString () : ex.getMessage ());
      return;
    }
    // a byte order mark is not part of the text
    if (!bBomIsChar && !aSB.isEmpty () && aSB.charAt (0) == '﻿')
      aSB.deleteCharAt (0);
    for (int i = 0; i < aSB.length (); i++)
    {
      final int nCP = aSB.codePointAt (i);
      // in an XML 1.1 document the characters of XML 1.1, as a character reference could give them
      if (!isCharRefValue (nCP))
        throw fatal ("The text included from '" +
                     m_sLocation +
                     "' contains the character U+" +
                     Integer.toHexString (nCP).toUpperCase (Locale.ROOT) +
                     ", which is not allowed in XML");
      if (nCP > 0xFFFF)
        i++;
    }
    if (!aSB.isEmpty ())
    {
      final char [] aText = new char [aSB.length ()];
      aSB.getChars (0, aText.length, aText, 0);
      m_aPendingText = aText;
    }
  }

  /**
   * XInclude 3.1: a syntactically invalid URI or IRI should be a fatal error. The escaping of 4.1.1
   * leaves every character but '%' valid, so the percent encoding is what remains to check.
   */
  private static boolean _isHexDigit (final char c)
  {
    return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
  }

  private static boolean _hasValidPercentEncoding (@NonNull final String sHref)
  {
    for (int i = sHref.indexOf ('%'); i >= 0; i = sHref.indexOf ('%', i + 1))
      if (i + 2 >= sHref.length () || !_isHexDigit (sHref.charAt (i + 1)) || !_isHexDigit (sHref.charAt (i + 2)))
        return false;
    return true;
  }

  /**
   * Processes the start tag of an <code>xi:include</code> element of the own document.
   */
  private void _startInclude (final int nDepth) throws SAXException
  {
    String sHref = null;
    String sParse = null;
    String sXPointer = null;
    String sEncoding = null;
    String sAccept = null;
    String sAcceptLanguage = null;
    final int nAttrs = super.getAttributeCount ();
    for (int i = 0; i < nAttrs; i++)
      if (super.getAttributeURI (i).isEmpty ())
        switch (super.getAttributeName (i).getQName ())
        {
          case "href":
            sHref = super.getAttributeValue (i);
            break;
          case "parse":
            sParse = super.getAttributeValue (i);
            break;
          case "xpointer":
            sXPointer = super.getAttributeValue (i);
            break;
          case "encoding":
            sEncoding = super.getAttributeValue (i);
            break;
          case "accept":
            sAccept = super.getAttributeValue (i);
            break;
          case "accept-language":
            sAcceptLanguage = super.getAttributeValue (i);
            break;
          default:
            break;
        }
    final boolean bText;
    if (sParse == null || sParse.equals ("xml"))
      bText = false;
    else
      if (sParse.equals ("text"))
        bText = true;
      else
        throw fatal ("The value '" + sParse + "' of the 'parse' attribute of xi:include is neither 'xml' nor 'text'");
    final boolean bSameDocument = sHref == null || sHref.isEmpty ();
    if (sHref != null && sHref.indexOf ('#') >= 0)
      throw fatal ("The 'href' attribute '" + sHref + "' of xi:include must not contain a fragment identifier");
    if (sHref != null && !_hasValidPercentEncoding (sHref))
      throw fatal ("The 'href' attribute '" + sHref + "' of xi:include is not a syntactically valid URI reference");
    if (bSameDocument && !bText && sXPointer == null)
      throw fatal ("An xi:include without 'href' (or with an empty one) must have an 'xpointer' attribute");
    if (bText && sXPointer != null)
      throw fatal ("An xi:include with parse='text' must not have an 'xpointer' attribute");
    _checkAcceptValue (this, sAccept, "accept");
    _checkAcceptValue (this, sAcceptLanguage, "accept-language");

    final IncludeContext aContext = new IncludeContext (nDepth,
                                                        m_aBases[nDepth - 1],
                                                        m_aLangs[nDepth - 1],
                                                        super.getNamespaceBindingCount () -
                                                                              super.getNamespaceDeclCount ());
    if (m_nContexts == m_aContexts.length)
      m_aContexts = Arrays.copyOf (m_aContexts, m_nContexts * 2);
    m_aContexts[m_nContexts++] = aContext;
    m_aContext = aContext;
    // the base of the xi:include element, which may have its own xml:base
    m_sHrefBase = m_aBases[nDepth];
    m_bSameDocument = bSameDocument;
    if (bSameDocument)
    {
      // the document itself is read again
      m_sHref = m_sDocURI;
      m_sLocation = m_sDocURI;
      if (m_sDocURI == null)
      {
        _resourceError ("the document has no system ID to read it again");
        return;
      }
    }
    else
    {
      m_sHref = sHref;
      m_sLocation = UriHelper.resolve (sHref, m_sHrefBase);
    }
    m_sXPointer = sXPointer;
    m_sAccept = sAccept;
    m_sAcceptLanguage = sAcceptLanguage;
    if (bText)
    {
      if (m_aIncluder == null && nDepth - m_nFallbackShift == 1)
        throw fatal ("Text must not be included at the document level");
      _includeText (sEncoding);
    }
    else
      _includeXml ();
  }

  /**
   * Handles a token of the own document between the start and the end of an <code>xi:include</code>
   * element, outside of a used fallback: only the end and the <code>xi:fallback</code> children
   * matter.
   */
  private void _skipIncludeChild (@NonNull final IncludeContext aContext, final int nToken) throws SAXException
  {
    if (nToken == START_ELEMENT)
    {
      final int nDepth = super.getDepth ();
      if (nDepth == aContext.m_nDepth + 1 && XINCLUDE_NS_URI.equals (super.getElementURI ()))
      {
        final String sLocal = super.getElementName ().getLocalName ();
        if (!sLocal.equals ("fallback"))
          throw fatal ("The element xi:" + sLocal + " must not be a child of xi:include");
        aContext.m_nFallbacks++;
        if (aContext.m_nFallbacks > 1)
          throw fatal ("An xi:include element must not have more than one xi:fallback child");
        if (aContext.m_bNeedFallback)
        {
          _pushBaseAndLang (nDepth);
          aContext.m_bInFallback = true;
          aContext.m_nFallbackDepth = nDepth;
          m_nFallbackShift += 2;
        }
      }
    }
    else
      if (nToken == END_ELEMENT && super.getDepth () == aContext.m_nDepth)
      {
        if (aContext.m_bNeedFallback && aContext.m_nFallbacks == 0)
          throw fatal ("The resource of an xi:include could not be included (" +
                       aContext.m_sResourceError +
                       ") and there is no xi:fallback");
        m_nContexts--;
        m_aContext = m_nContexts > 0 ? m_aContexts[m_nContexts - 1] : null;
        if (aContext.m_nDepth == m_nSelSourceDepth)
        {
          // the selected element was an xi:include: back to the source infoset
          m_bSelectionOpen = false;
          m_nSelSourceDepth = 0;
          m_nSelShift = 0;
          m_bProcessing = false;
        }
      }
  }

  /**
   * Intra-document reference: the includer selects the element of the current start tag, which is
   * processed like an included item (XInclude 4.5), so a selected <code>xi:include</code> is
   * replaced by what it includes.
   *
   * @return <code>true</code> if the current token is the start of the selected element,
   *         <code>false</code> if an inclusion was started instead
   */
  private boolean _selectCurrent () throws SAXException
  {
    final int nDepth = super.getDepth ();
    m_bProcessing = true;
    m_bSelectionOpen = true;
    m_nSelSourceDepth = nDepth;
    m_nSelShift = nDepth - 1;
    if (XINCLUDE_NS_URI.equals (super.getElementURI ()))
    {
      final String sLocal = super.getElementName ().getLocalName ();
      if (sLocal.equals ("include"))
      {
        _startInclude (nDepth);
        return false;
      }
      if (sLocal.equals ("fallback"))
        throw fatal ("An xi:fallback element must be a child of xi:include");
    }
    return true;
  }

  /**
   * Ends the child: tries the next pointer part or reports a resource error if nothing was
   * identified.
   */
  private void _endChild () throws SAXException
  {
    _closeChild ();
    if (m_aPointer != null && !m_bMatched)
    {
      m_nPartIndex++;
      if (m_nPartIndex < m_aPointer.getParts ().size ())
      {
        // nothing was handed out: the next part is evaluated on the document read again
        _openChild ();
        return;
      }
      _resourceError ("the xpointer '" + m_sXPointer + "' identifies no element");
    }
  }

  /**
   * @return The next token of the child to hand out, or {@link #NO_TOKEN} if the child has ended
   */
  private int _nextFromChild () throws IOException, SAXException
  {
    final XIncludeScanner aChild = m_aChild;
    while (true)
    {
      final int nToken = aChild.next ();
      if (nToken == DOCTYPE)
        continue;
      if (nToken == END_DOCUMENT)
      {
        _endChild ();
        return NO_TOKEN;
      }
      if (m_bSameDocument)
      {
        // the source infoset; the child hands out the selected element at depth 1
        if (m_nSelDepth > 0)
        {
          if (!aChild.m_bSelectionOpen)
          {
            m_nSelDepth = 0;
            m_bPartDone = true;
            // a selected xi:include ended without a token of its own
            if (aChild.m_nSelSourceDepth == 0)
              continue;
            m_bNsOverlay = true;
            return nToken;
          }
          if ((nToken == START_ELEMENT || nToken == END_ELEMENT) && aChild.getDepth () == 1)
          {
            if (nToken == START_ELEMENT)
              _prepareTopStart ();
            else
              m_bNsOverlay = true;
          }
          return nToken;
        }
        if (m_bPartDone)
          continue;
        if (nToken == START_ELEMENT)
        {
          if (_matchStart (aChild.getDepth ()))
          {
            m_bMatched = true;
            m_nSelDepth = 1;
            if (aChild._selectCurrent ())
            {
              _prepareTopStart ();
              return nToken;
            }
          }
        }
        else
          if (nToken == END_ELEMENT)
            _matchEnd (aChild.getDepth ());
        continue;
      }
      if (m_aPointer == null)
      {
        // the whole document: the document element is the top element
        if ((nToken == START_ELEMENT || nToken == END_ELEMENT) && aChild.getDepth () == 1)
        {
          if (nToken == START_ELEMENT)
            _prepareTopStart ();
          else
            m_bNsOverlay = true;
        }
        return nToken;
      }
      if (m_nSelDepth > 0)
      {
        if (nToken == END_ELEMENT && aChild.getDepth () == m_nSelDepth)
        {
          m_nSelDepth = 0;
          m_bPartDone = true;
          m_bNsOverlay = true;
        }
        return nToken;
      }
      if (m_bPartDone)
        continue;
      if (nToken == START_ELEMENT)
      {
        final int nDepth = aChild.getDepth ();
        if (_matchStart (nDepth))
        {
          m_bMatched = true;
          m_nSelDepth = nDepth;
          m_nDepthOffset = m_aContext.m_nDepth - m_nFallbackShift - m_nSelShift - nDepth;
          _prepareTopStart ();
          return nToken;
        }
      }
      else
        if (nToken == END_ELEMENT)
          _matchEnd (aChild.getDepth ());
    }
  }

  private void _checkResultDocumentLevel (final int nToken) throws SAXException
  {
    // only the document scanner sees the document level of the result
    if (m_aIncluder != null || getDepth () > (nToken == START_ELEMENT ? 1 : 0))
      return;
    if (nToken == START_ELEMENT)
    {
      m_nRootElements++;
      if (m_nRootElements > 1)
        throw fatal ("The inclusion results in more than one document element");
    }
    else
      if (nToken == CHARACTERS)
        throw fatal ("The inclusion results in text at the document level");
  }

  @Override
  public int next () throws IOException, SAXException
  {
    m_bNsOverlay = false;
    m_bAttrOverlay = false;
    if (m_nSelSourceDepth > 0 && !m_bSelectionOpen)
    {
      // the end tag of the selected element was the last token: back to the source infoset
      m_nSelSourceDepth = 0;
      m_nSelShift = 0;
      m_bProcessing = false;
    }
    while (true)
    {
      if (m_aChild != null)
      {
        final int nToken = _nextFromChild ();
        if (nToken != NO_TOKEN)
        {
          m_nSource = SRC_CHILD;
          if (nToken == START_ELEMENT || nToken == CHARACTERS)
            _checkResultDocumentLevel (nToken);
          return nToken;
        }
        continue;
      }
      if (m_aPendingText != null)
      {
        m_aText = m_aPendingText;
        m_aPendingText = null;
        m_nSource = SRC_TEXT;
        return CHARACTERS;
      }
      m_nSource = SRC_SELF;
      final int nToken = super.next ();
      if (!m_bProcessing)
      {
        // outside of what the includer selects: the source as it is, for the evaluation of its
        // xpointer
        if (nToken == START_ELEMENT)
          _pushBaseAndLang (super.getDepth ());
        return nToken;
      }
      final IncludeContext aContext = m_nContexts > 0 ? m_aContexts[m_nContexts - 1] : null;
      if (aContext != null && !aContext.m_bInFallback)
      {
        _skipIncludeChild (aContext, nToken);
        continue;
      }
      switch (nToken)
      {
        case START_ELEMENT:
        {
          final int nDepth = super.getDepth ();
          _pushBaseAndLang (nDepth);
          if (XINCLUDE_NS_URI.equals (super.getElementURI ()))
          {
            final String sLocal = super.getElementName ().getLocalName ();
            if (sLocal.equals ("include"))
            {
              _startInclude (nDepth);
              continue;
            }
            if (sLocal.equals ("fallback"))
              throw fatal ("An xi:fallback element must be a child of xi:include");
          }
          _checkResultDocumentLevel (nToken);
          return nToken;
        }
        case END_ELEMENT:
          if (aContext != null && super.getDepth () == aContext.m_nFallbackDepth)
          {
            // the end of the used xi:fallback: back to skipping the rest of the xi:include
            aContext.m_bInFallback = false;
            m_nFallbackShift -= 2;
            continue;
          }
          // the end of the selected element of an intra-document reference
          if (m_nSelSourceDepth > 0 && super.getDepth () == m_nSelSourceDepth)
            m_bSelectionOpen = false;
          return nToken;
        case CHARACTERS:
          if (m_nFallbackShift > 0 && m_aIncluder == null && getDepth () == 0)
          {
            // white space of a fallback at the document level is dropped, other text is an error
            if (XmlChars.isAllWS (super.getTextBuffer (), super.getTextStart (), super.getTextLength ()))
              continue;
            _checkResultDocumentLevel (nToken);
          }
          return nToken;
        case END_DOCUMENT:
          if (m_aIncluder == null && m_nRootElements == 0)
            throw fatal ("The inclusion results in no document element");
          return nToken;
        default:
          return nToken;
      }
    }
  }

  @Override
  public int getDepth ()
  {
    return switch (m_nSource)
    {
      case SRC_CHILD -> m_aChild.getDepth () + m_nDepthOffset;
      // the text replaces the xi:include element, which is still open
      case SRC_TEXT -> super.getDepth () - m_nFallbackShift - m_nSelShift - 1;
      default -> super.getDepth () - m_nFallbackShift - m_nSelShift;
    };
  }

  @Override
  public XmlName getElementName ()
  {
    return m_nSource == SRC_CHILD ? m_aChild.getElementName () : super.getElementName ();
  }

  @Override
  public String getElementURI ()
  {
    return m_nSource == SRC_CHILD ? m_aChild.getElementURI () : super.getElementURI ();
  }

  @Override
  public int getAttributeCount ()
  {
    if (m_bAttrOverlay)
      return m_nOvAttrCount;
    return m_nSource == SRC_CHILD ? m_aChild.getAttributeCount () : super.getAttributeCount ();
  }

  @Override
  public XmlName getAttributeName (final int i)
  {
    if (m_bAttrOverlay)
      return m_aOvNames[i];
    return m_nSource == SRC_CHILD ? m_aChild.getAttributeName (i) : super.getAttributeName (i);
  }

  @Override
  public String getAttributeURI (final int i)
  {
    if (m_bAttrOverlay)
      return m_aOvURIs[i];
    return m_nSource == SRC_CHILD ? m_aChild.getAttributeURI (i) : super.getAttributeURI (i);
  }

  @Override
  public String getAttributeValue (final int i)
  {
    if (m_bAttrOverlay)
      return m_aOvValues[i];
    return m_nSource == SRC_CHILD ? m_aChild.getAttributeValue (i) : super.getAttributeValue (i);
  }

  @Override
  public char @NonNull [] getAttributeValueBuffer ()
  {
    if (m_bAttrOverlay)
      return m_aOvChars;
    return m_nSource == SRC_CHILD ? m_aChild.getAttributeValueBuffer () : super.getAttributeValueBuffer ();
  }

  @Override
  public int getAttributeValueStart (final int i)
  {
    if (m_bAttrOverlay)
      return m_aOvStarts[i];
    return m_nSource == SRC_CHILD ? m_aChild.getAttributeValueStart (i) : super.getAttributeValueStart (i);
  }

  @Override
  public int getAttributeValueLength (final int i)
  {
    if (m_bAttrOverlay)
      return m_aOvValues[i].length ();
    return m_nSource == SRC_CHILD ? m_aChild.getAttributeValueLength (i) : super.getAttributeValueLength (i);
  }

  @Override
  public String getAttributeType (final int i)
  {
    if (m_bAttrOverlay)
      return m_aOvDecls[i] == null ? "CDATA" : m_aOvDecls[i].getType ().getSaxName ();
    return m_nSource == SRC_CHILD ? m_aChild.getAttributeType (i) : super.getAttributeType (i);
  }

  @Override
  public DtdAttributeDecl getAttributeDecl (final int i)
  {
    if (m_bAttrOverlay)
      return m_aOvDecls[i];
    return m_nSource == SRC_CHILD ? m_aChild.getAttributeDecl (i) : super.getAttributeDecl (i);
  }

  @Override
  public boolean isAttributeSpecified (final int i)
  {
    if (m_bAttrOverlay)
      return m_aOvSpecified[i];
    return m_nSource == SRC_CHILD ? m_aChild.isAttributeSpecified (i) : super.isAttributeSpecified (i);
  }

  @Override
  public boolean isAttributeNamespaceDecl (final int i)
  {
    if (m_bAttrOverlay)
      return m_aOvNsDecl[i];
    return m_nSource == SRC_CHILD ? m_aChild.isAttributeNamespaceDecl (i) : super.isAttributeNamespaceDecl (i);
  }

  @Override
  public int getNamespaceDeclCount ()
  {
    if (m_bNsOverlay)
      return m_nTopNsCount;
    return m_nSource == SRC_CHILD ? m_aChild.getNamespaceDeclCount () : super.getNamespaceDeclCount ();
  }

  @Override
  public String getNamespaceDeclPrefix (final int i)
  {
    if (m_bNsOverlay)
      return m_aTopNsPrefixes[i];
    return m_nSource == SRC_CHILD ? m_aChild.getNamespaceDeclPrefix (i) : super.getNamespaceDeclPrefix (i);
  }

  @Override
  public String getNamespaceDeclURI (final int i)
  {
    if (m_bNsOverlay)
      return m_aTopNsURIs[i];
    return m_nSource == SRC_CHILD ? m_aChild.getNamespaceDeclURI (i) : super.getNamespaceDeclURI (i);
  }

  @Override
  public int getNamespaceBindingCount ()
  {
    return m_nSource == SRC_CHILD ? m_aChild.getNamespaceBindingCount () : super.getNamespaceBindingCount ();
  }

  @Override
  public String getNamespaceBindingPrefix (final int i)
  {
    return m_nSource == SRC_CHILD ? m_aChild.getNamespaceBindingPrefix (i) : super.getNamespaceBindingPrefix (i);
  }

  @Override
  public String getNamespaceBindingURI (final int i)
  {
    return m_nSource == SRC_CHILD ? m_aChild.getNamespaceBindingURI (i) : super.getNamespaceBindingURI (i);
  }

  @Override
  public String getNamespaceURI (@NonNull final String sPrefix)
  {
    return m_nSource == SRC_CHILD ? m_aChild.getNamespaceURI (sPrefix) : super.getNamespaceURI (sPrefix);
  }

  @Override
  public char @NonNull [] getTextBuffer ()
  {
    return switch (m_nSource)
    {
      case SRC_CHILD -> m_aChild.getTextBuffer ();
      case SRC_TEXT -> m_aText;
      default -> super.getTextBuffer ();
    };
  }

  @Override
  public int getTextStart ()
  {
    return switch (m_nSource)
    {
      case SRC_CHILD -> m_aChild.getTextStart ();
      case SRC_TEXT -> 0;
      default -> super.getTextStart ();
    };
  }

  @Override
  public int getTextLength ()
  {
    return switch (m_nSource)
    {
      case SRC_CHILD -> m_aChild.getTextLength ();
      case SRC_TEXT -> m_aText.length;
      default -> super.getTextLength ();
    };
  }

  @Override
  public String getText ()
  {
    return switch (m_nSource)
    {
      case SRC_CHILD -> m_aChild.getText ();
      case SRC_TEXT -> new String (m_aText);
      default -> super.getText ();
    };
  }

  @Override
  public boolean isIgnorableWhitespace ()
  {
    return switch (m_nSource)
    {
      case SRC_CHILD -> m_aChild.isIgnorableWhitespace ();
      case SRC_TEXT -> false;
      default -> super.isIgnorableWhitespace ();
    };
  }

  @Override
  public boolean isInCData ()
  {
    return switch (m_nSource)
    {
      case SRC_CHILD -> m_aChild.isInCData ();
      case SRC_TEXT -> false;
      default -> super.isInCData ();
    };
  }

  @Override
  public XmlName getPITarget ()
  {
    return m_nSource == SRC_CHILD ? m_aChild.getPITarget () : super.getPITarget ();
  }

  @Override
  public String getPIData ()
  {
    return m_nSource == SRC_CHILD ? m_aChild.getPIData () : super.getPIData ();
  }

  @Override
  public String getEntityName ()
  {
    return m_nSource == SRC_CHILD ? m_aChild.getEntityName () : super.getEntityName ();
  }

  @Override
  public String getPublicId ()
  {
    return m_nSource == SRC_CHILD ? m_aChild.getPublicId () : super.getPublicId ();
  }

  @Override
  public String getSystemId ()
  {
    return m_nSource == SRC_CHILD ? m_aChild.getSystemId () : super.getSystemId ();
  }

  @Override
  public int getLineNumber ()
  {
    return m_nSource == SRC_CHILD ? m_aChild.getLineNumber () : super.getLineNumber ();
  }

  @Override
  public int getColumnNumber ()
  {
    return m_nSource == SRC_CHILD ? m_aChild.getColumnNumber () : super.getColumnNumber ();
  }

  @Override
  public String getEncoding ()
  {
    return m_nSource == SRC_CHILD ? m_aChild.getEncoding () : super.getEncoding ();
  }
}
