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
package com.helger.xmlparser.dom.fast;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.SAXException;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dom.DomBuildOptions;
import com.helger.xmlparser.dom.fast.FastDocument.DefaultAttribute;
import com.helger.xmlparser.dtd.Dtd;
import com.helger.xmlparser.dtd.DtdAttributeDecl;
import com.helger.xmlparser.dtd.DtdElementDecl;
import com.helger.xmlparser.dtd.DtdEntityDecl;
import com.helger.xmlparser.dtd.DtdNotationDecl;
import com.helger.xmlparser.dtd.EDtdAttributeType;
import com.helger.xmlparser.parser.XmlChars;
import com.helger.xmlparser.parser.XmlName;
import com.helger.xmlparser.parser.XmlScanner;

/**
 * Builds a {@link FastDocument} from the tokens of an {@link XmlScanner}. An instance may be reused
 * for several documents, but not concurrently.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class FastDomBuilder
{
  private static final int WS_CACHE_MAX_LEN = 64;
  private static final int WS_CACHE_SIZE = 256;
  private static final int PENDING_NONE = 0;
  private static final int PENDING_TEXT = 1;
  private static final int PENDING_CDATA = 2;

  private final DomBuildOptions m_aOptions;
  private final boolean m_bNamespaceAware;
  private final boolean m_bIgnoreECW;
  private final boolean m_bExpandEntities;
  private final boolean m_bIgnoreComments;
  private final boolean m_bCoalescing;

  // shared white space strings of up to WS_CACHE_MAX_LEN characters
  private final String [] m_aWSCache = new String [WS_CACHE_SIZE];
  // XmlName to FastName per build (element and attribute names may have different URIs)
  // keyed by identity: the scanner's symbol table interns one XmlName per distinct name
  private final IdentityHashMap <XmlName, FastName> m_aElementNames = new IdentityHashMap <> ();
  private final IdentityHashMap <XmlName, FastName> m_aAttrNames = new IdentityHashMap <> ();
  private final StringBuilder m_aTextSB = new StringBuilder ();

  // state of one build
  private FastDocument m_aDoc;
  private AbstractFastParentNode m_aCurrent;
  private int m_nPendingKind;
  private String m_sPendingText;
  private boolean m_bPendingMulti;
  private boolean m_bPendingECW;
  // per open entity boundary: true if an entity reference node was created for it
  private boolean [] m_aEntityStack = new boolean [8];
  private int m_nEntityDepth;
  // The content of the first reference to an entity is copied into its (empty) Entity node
  private Map <String, FastEntity> m_aEntitiesToFill;
  private FastEntity m_aCaptureEntity;
  private int m_nCaptureDepth;
  private AbstractFastParentNode m_aCaptureParent;
  private AbstractFastNode m_aCaptureLastChild;
  private boolean m_bCapturePending;
  private int m_nCapturePendingLen;

  /**
   * @param aOptions
   *        The build options. They are read once in the constructor. May not be <code>null</code>.
   */
  public FastDomBuilder (@NonNull final DomBuildOptions aOptions)
  {
    m_aOptions = aOptions;
    m_bNamespaceAware = aOptions.isNamespaceAware ();
    m_bIgnoreECW = aOptions.isIgnoringElementContentWhitespace ();
    m_bExpandEntities = aOptions.isExpandEntityReferences ();
    m_bIgnoreComments = aOptions.isIgnoringComments ();
    m_bCoalescing = aOptions.isCoalescing ();
  }

  /**
   * @return The options this builder was created with. Never <code>null</code>.
   */
  @NonNull
  public DomBuildOptions getOptions ()
  {
    return m_aOptions;
  }

  @NonNull
  private String _getWSString (final char @NonNull [] aBuf, final int nStart, final int nLen)
  {
    // Indentation repeats throughout a document: equal white space text nodes share one String.
    // A collision simply replaces the slot
    int nHash = 0;
    for (int i = 0; i < nLen; i++)
      nHash = 31 * nHash + aBuf[nStart + i];
    final int nIndex = (nHash ^ (nHash >>> 16)) & (WS_CACHE_SIZE - 1);
    String ret = m_aWSCache[nIndex];
    if (ret != null && ret.length () == nLen)
    {
      boolean bSame = true;
      for (int i = 0; i < nLen; i++)
        if (ret.charAt (i) != aBuf[nStart + i])
        {
          bSame = false;
          break;
        }
      if (bSame)
        return ret;
    }
    ret = new String (aBuf, nStart, nLen);
    m_aWSCache[nIndex] = ret;
    return ret;
  }

  @NonNull
  private String _createString (final char @NonNull [] aBuf, final int nStart, final int nLen)
  {
    if (nLen <= WS_CACHE_MAX_LEN && XmlChars.isAllWS (aBuf, nStart, nLen))
      return _getWSString (aBuf, nStart, nLen);
    return new String (aBuf, nStart, nLen);
  }

  private void _flushText ()
  {
    final int nKind = m_nPendingKind;
    if (nKind == PENDING_NONE)
      return;
    m_nPendingKind = PENDING_NONE;
    // Text is collected until the next non-text token, as the scanner splits one text node into
    // several chunks at buffer ends
    final String sText = m_bPendingMulti ? m_aTextSB.toString () : m_sPendingText;
    m_sPendingText = null;
    // text outside the document element cannot be represented
    if (m_aCurrent == m_aDoc)
      return;
    final FastText aText;
    if (nKind == PENDING_CDATA)
      aText = new FastCDATASection (m_aDoc, sText);
    else
    {
      aText = new FastText (m_aDoc, sText);
      if (m_bPendingECW)
        aText.m_nFlags |= AbstractFastNode.F_ELEMENT_CONTENT_WS;
    }
    m_aCurrent.linkBefore (aText, null);
  }

  private void _addCharacters (@NonNull final XmlScanner aScanner)
  {
    final boolean bIgnorable = aScanner.isIgnorableWhitespace ();
    if (bIgnorable && m_bIgnoreECW)
      return;
    final int nKind = aScanner.isInCData () && !m_bCoalescing ? PENDING_CDATA : PENDING_TEXT;
    final char [] aBuf = aScanner.getTextBuffer ();
    final int nStart = aScanner.getTextStart ();
    final int nLen = aScanner.getTextLength ();
    // A single chunk stays a String; the StringBuilder is only used from the second chunk on
    if (m_nPendingKind != nKind)
    {
      _flushText ();
      m_nPendingKind = nKind;
      m_sPendingText = _createString (aBuf, nStart, nLen);
      m_bPendingMulti = false;
      m_bPendingECW = bIgnorable;
      return;
    }
    if (!m_bPendingMulti)
    {
      if (m_sPendingText.isEmpty ())
      {
        // first chunk of a CDATA section
        m_sPendingText = _createString (aBuf, nStart, nLen);
        m_bPendingECW &= bIgnorable;
        return;
      }
      m_aTextSB.setLength (0);
      m_aTextSB.append (m_sPendingText);
      m_sPendingText = null;
      m_bPendingMulti = true;
    }
    // The node is element content white space only if all its chunks are
    m_aTextSB.append (aBuf, nStart, nLen);
    m_bPendingECW &= bIgnorable;
  }

  @NonNull
  private FastName _getName (@NonNull final IdentityHashMap <XmlName, FastName> aCache,
                             @NonNull final XmlName aXmlName,
                             @NonNull final String sURI)
  {
    final FastName aCached = aCache.get (aXmlName);
    final String sRealURI = sURI.isEmpty () ? null : sURI;
    // The same prefixed name may be bound to different URIs in different scopes: the cache
    // keeps the last binding and is only a hit if the URI matches
    if (aCached != null)
    {
      final String sCachedURI = aCached.getNamespaceURI ();
      if (sCachedURI == sRealURI || (sCachedURI != null && sCachedURI.equals (sRealURI)))
        return aCached;
    }
    final FastName ret;
    if (m_bNamespaceAware)
      ret = m_aDoc.getOrCreateName (sRealURI,
                                    aXmlName.getQName (),
                                    aXmlName.hasPrefix () ? aXmlName.getPrefix () : null,
                                    aXmlName.getLocalName ());
    else
      ret = m_aDoc.getOrCreateName (aXmlName.getQName ());
    aCache.put (aXmlName, ret);
    return ret;
  }

  private void _startElement (@NonNull final XmlScanner aScanner)
  {
    _flushText ();
    final XmlName aXmlName = aScanner.getElementName ();
    final FastName aName = _getName (m_aElementNames,
                                     aXmlName,
                                     m_bNamespaceAware ? aScanner.getElementURI () : "");
    final FastElement aElement = new FastElement (m_aDoc, aName);
    final int nAttrs = aScanner.getAttributeCount ();
    if (nAttrs > 0)
    {
      final FastAttr [] aAttrs = new FastAttr [nAttrs];
      for (int i = 0; i < nAttrs; i++)
      {
        final FastName aAttrName = _getName (m_aAttrNames,
                                             aScanner.getAttributeName (i),
                                             m_bNamespaceAware ? aScanner.getAttributeURI (i) : "");
        final FastAttr aAttr = new FastAttr (m_aDoc, aAttrName, aScanner.getAttributeValue (i));
        // The attribute array is filled directly (exact size, no addAttr), the owner set here
        int nFlags = AbstractFastNode.F_OWNED;
        if (aScanner.isAttributeSpecified (i))
          nFlags |= AbstractFastNode.F_SPECIFIED;
        final DtdAttributeDecl aDecl = aScanner.getAttributeDecl (i);
        if (aDecl != null)
        {
          final EDtdAttributeType eType = aDecl.getType ();
          if (eType == EDtdAttributeType.ID)
            nFlags |= AbstractFastNode.F_ID;
          nFlags |= (eType.ordinal () + 1) << AbstractFastNode.ATTR_TYPE_SHIFT;
        }
        aAttr.m_nFlags = (short) nFlags;
        aAttr.m_aOwner = aElement;
        aAttrs[i] = aAttr;
      }
      aElement.m_aAttrs = aAttrs;
    }
    // linkBefore without counting: the document is not visible before build () returns
    m_aCurrent.linkBefore (aElement, null);
    m_aCurrent = aElement;
  }

  private void _endElement ()
  {
    _flushText ();
    m_aCurrent = m_aCurrent.getFastParent ();
  }

  private static boolean _isPredefinedEntity (@NonNull final String sName)
  {
    switch (sName)
    {
      case "lt":
      case "gt":
      case "amp":
      case "apos":
      case "quot":
        return true;
      default:
        return false;
    }
  }

  private int _getPendingLength ()
  {
    if (m_nPendingKind == PENDING_NONE)
      return 0;
    return m_bPendingMulti ? m_aTextSB.length () : m_sPendingText.length ();
  }

  private void _startEntity (@NonNull final String sName)
  {
    if (m_nEntityDepth == m_aEntityStack.length)
      m_aEntityStack = Arrays.copyOf (m_aEntityStack, m_nEntityDepth * 2);
    // Parameter entities (DTD) and the predefined entities (plain characters) never get a node
    final boolean bRelevant = m_aCurrent != m_aDoc && !sName.startsWith ("%") && !_isPredefinedEntity (sName);
    final boolean bCreate = bRelevant && !m_bExpandEntities;
    m_aEntityStack[m_nEntityDepth++] = bCreate;
    if (bCreate)
    {
      _flushText ();
      final FastEntityReference aRef = new FastEntityReference (m_aDoc, sName);
      m_aCurrent.linkBefore (aRef, null);
      m_aCurrent = aRef;
    }
    // The DTD keeps only the replacement text, not nodes: the nodes created for the first
    // expansion of an entity are copied into its Entity node. Pending text and the last child
    // are remembered, as text before the entity may merge with the text at its start
    if (bRelevant && m_aCaptureEntity == null && m_aEntitiesToFill != null)
    {
      final FastEntity aEntity = m_aEntitiesToFill.remove (sName);
      if (aEntity != null)
      {
        m_aCaptureEntity = aEntity;
        m_nCaptureDepth = m_nEntityDepth;
        m_aCaptureParent = m_aCurrent;
        final AbstractFastNode aFirst = m_aCurrent.m_aFirstChild;
        m_aCaptureLastChild = aFirst == null ? null : aFirst.m_aPrev;
        m_bCapturePending = m_nPendingKind != PENDING_NONE;
        m_nCapturePendingLen = _getPendingLength ();
      }
    }
  }

  @NonNull
  private FastText _createTextNode (final boolean bCData, @NonNull final String sText)
  {
    return bCData ? new FastCDATASection (m_aDoc, sText) : new FastText (m_aDoc, sText);
  }

  /**
   * Copies the nodes created for the entity that ends now into its Entity node.
   */
  private void _finishCapture ()
  {
    final FastEntity aEntity = m_aCaptureEntity;
    final AbstractFastParentNode aParent = m_aCaptureParent;
    m_aCaptureEntity = null;
    m_aCaptureParent = null;
    // Defensive: entities are well-balanced, so the current node should be the capture parent again
    if (m_aCurrent != aParent)
      return;
    final AbstractFastNode aFirst = m_aCaptureLastChild == null ? aParent.m_aFirstChild : m_aCaptureLastChild.m_aNext;
    m_aCaptureLastChild = null;
    for (AbstractFastNode aCur = aFirst; aCur != null; aCur = aCur.m_aNext)
    {
      if (aCur == aFirst && m_bCapturePending && aCur instanceof final FastText aText)
      {
        // Only the part of the merged text node that came from the entity belongs to it
        // the text pending at the start of the entity was merged into this node
        final String sRest = aText.m_sData.substring (Math.min (m_nCapturePendingLen, aText.m_sData.length ()));
        if (!sRest.isEmpty ())
          aEntity.linkBefore (_createTextNode (aText instanceof FastCDATASection, sRest), null);
      }
      else
        aEntity.linkBefore (FastNodeCopier.copy (aCur, m_aDoc, true, (short) 0), null);
    }
    // Text at the end of the entity is still pending and not yet a node
    if (m_nPendingKind != PENDING_NONE)
    {
      final String sPending = m_bPendingMulti ? m_aTextSB.toString () : m_sPendingText;
      final int nSkip = m_bCapturePending && aFirst == null ? Math.min (m_nCapturePendingLen, sPending.length ()) : 0;
      if (nSkip < sPending.length ())
        aEntity.linkBefore (_createTextNode (m_nPendingKind == PENDING_CDATA, sPending.substring (nSkip)), null);
    }
    aEntity.internalSetReadOnly (true);
  }

  private void _endEntity ()
  {
    if (m_nEntityDepth == 0)
      return;
    final boolean bCapture = m_aCaptureEntity != null && m_nCaptureDepth == m_nEntityDepth;
    if (m_aEntityStack[--m_nEntityDepth])
    {
      _flushText ();
      final AbstractFastParentNode aRef = m_aCurrent;
      if (bCapture)
        _finishCapture ();
      // The content of an entity reference is read-only once it is complete
      m_aCurrent = aRef.getFastParent ();
      aRef.internalSetReadOnly (true);
    }
    else
      if (bCapture)
        _finishCapture ();
  }

  private void _skippedEntity (@NonNull final String sName)
  {
    if (sName.startsWith ("%") || m_aCurrent == m_aDoc)
      return;
    _flushText ();
    // An entity that was not read (e.g. external and not loaded) becomes an empty reference
    final FastEntityReference aRef = new FastEntityReference (m_aDoc, sName);
    aRef.internalSetReadOnly (false);
    m_aCurrent.linkBefore (aRef, null);
  }

  @Nullable
  private static String _getDefaultAttrNamespace (@NonNull final String sQName)
  {
    // Only these namespaces are fixed; other prefixes are resolved in the scope of the element
    // when the default is applied
    if (sQName.equals ("xmlns") || sQName.startsWith ("xmlns:"))
      return FastDomHelper.XMLNS_NS_URI;
    if (sQName.startsWith ("xml:"))
      return FastDomHelper.XML_NS_URI;
    return null;
  }

  private void _doctype (@NonNull final XmlScanner aScanner)
  {
    final Dtd aDtd = aScanner.getDtd ();
    if (aDtd == null)
      return;
    final FastDocumentType aDocType = new FastDocumentType (m_aDoc,
                                                            aDtd.getName ().getQName (),
                                                            aDtd.getPublicID (),
                                                            aDtd.getSystemID (),
                                                            aDtd.getInternalSubset ());
    for (final DtdEntityDecl aDecl : aDtd.getGeneralEntities ())
    {
      final FastEntity aEntity = new FastEntity (m_aDoc,
                                                 aDecl.getName (),
                                                 aDecl.getPublicID (),
                                                 aDecl.getSystemID (),
                                                 aDecl.getNotation ());
      aDocType.internalAddEntity (aEntity);
      // Unparsed entities have no replacement text and so no children
      if (!aDecl.isUnparsed ())
      {
        if (m_aEntitiesToFill == null)
          m_aEntitiesToFill = new HashMap <> ();
        m_aEntitiesToFill.put (aDecl.getName (), aEntity);
      }
    }
    for (final DtdNotationDecl aDecl : aDtd.getNotations ())
      aDocType.internalAddNotation (new FastNotation (m_aDoc, aDecl.getName (), aDecl.getPublicID (), aDecl.getSystemID ()));
    m_aDoc.internalSetDoctype (aDocType);

    // Remember the attribute defaults to restore removed attributes
    Map <String, List <DefaultAttribute>> aDefaults = null;
    for (final DtdElementDecl aElementDecl : aDtd.getElements ().values ())
    {
      List <DefaultAttribute> aList = null;
      for (final DtdAttributeDecl aAttrDecl : aElementDecl.getAttributes ())
        if (aAttrDecl.hasDefaultValue ())
        {
          if (aList == null)
            aList = new ArrayList <> ();
          final String sQName = aAttrDecl.getName ().getQName ();
          aList.add (new DefaultAttribute (sQName,
                                                        m_bNamespaceAware ? _getDefaultAttrNamespace (sQName) : null,
                                                        aAttrDecl.getDefaultValue (),
                                                        aAttrDecl.getType () == EDtdAttributeType.ID));
        }
      if (aList != null)
      {
        if (aDefaults == null)
          aDefaults = new HashMap <> ();
        aDefaults.put (aElementDecl.getName ().getQName (), aList);
      }
    }
    m_aDoc.internalSetDefaultAttributes (aDefaults);
  }

  /**
   * Builds a document from the scanner. The scanner must have its input set (
   * {@link XmlScanner#setInput(org.xml.sax.InputSource)}); it is not reset afterwards.
   *
   * @param aScanner
   *        The scanner. May not be <code>null</code>.
   * @param sDocumentURI
   *        The document URI. May be <code>null</code>.
   * @return The new document. Never <code>null</code>.
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on parse error
   */
  @NonNull
  public FastDocument build (@NonNull final XmlScanner aScanner, @Nullable final String sDocumentURI) throws IOException,
                                                                                                         SAXException
  {
    final FastDocument aDoc = new FastDocument ();
    m_aDoc = aDoc;
    m_aCurrent = aDoc;
    m_nPendingKind = PENDING_NONE;
    m_sPendingText = null;
    m_nEntityDepth = 0;
    m_aEntitiesToFill = null;
    m_aCaptureEntity = null;
    m_aCaptureParent = null;
    m_aCaptureLastChild = null;
    m_aElementNames.clear ();
    m_aAttrNames.clear ();
    try
    {
      aDoc.setDocumentURI (sDocumentURI);
      boolean bRunning = true;
      while (bRunning)
      {
        switch (aScanner.next ())
        {
          case XmlScanner.START_ELEMENT:
            _startElement (aScanner);
            break;
          case XmlScanner.END_ELEMENT:
            _endElement ();
            break;
          case XmlScanner.CHARACTERS:
            if (m_aCurrent != aDoc)
              _addCharacters (aScanner);
            break;
          case XmlScanner.COMMENT:
            // an ignored comment does not split the text around it
            if (!m_bIgnoreComments)
            {
              _flushText ();
              m_aCurrent.linkBefore (new FastComment (aDoc,
                                                      new String (aScanner.getTextBuffer (),
                                                                  aScanner.getTextStart (),
                                                                  aScanner.getTextLength ())),
                                     null);
            }
            break;
          case XmlScanner.PROCESSING_INSTRUCTION:
            _flushText ();
            m_aCurrent.linkBefore (new FastProcessingInstruction (aDoc,
                                                                  aScanner.getPITarget ().getQName (),
                                                                  aScanner.getPIData ()),
                                   null);
            break;
          case XmlScanner.START_CDATA:
            if (!m_bCoalescing)
            {
              _flushText ();
              // an empty CDATA section still creates a node
              m_nPendingKind = PENDING_CDATA;
              m_sPendingText = "";
              m_bPendingMulti = false;
              m_bPendingECW = false;
            }
            break;
          case XmlScanner.END_CDATA:
            if (!m_bCoalescing)
              _flushText ();
            break;
          case XmlScanner.DOCTYPE:
            _doctype (aScanner);
            break;
          case XmlScanner.START_ENTITY:
            _startEntity (aScanner.getEntityName ());
            break;
          case XmlScanner.END_ENTITY:
            _endEntity ();
            break;
          case XmlScanner.SKIPPED_ENTITY:
            _skippedEntity (aScanner.getEntityName ());
            break;
          case XmlScanner.END_DOCUMENT:
            _flushText ();
            bRunning = false;
            break;
          default:
            // ignore tokens unknown to this builder
            break;
        }
      }
      aDoc.setXmlVersion ("1.1".equals (aScanner.getXMLVersion ()) ? "1.1" : "1.0");
      aDoc.setXmlStandalone (aScanner.isStandalone ());
      final String sDocEncoding = aScanner.getDocumentEncoding ();
      aDoc.internalSetInputEncoding (sDocEncoding);
      aDoc.internalSetXmlEncoding (aScanner.getDeclaredEncoding ());
      // The nodes were linked without counting: count once for the finished tree
      aDoc.m_nModCount++;
      return aDoc;
    }
    finally
    {
      // The builder may be reused: it must not keep the last document alive
      m_aDoc = null;
      m_aEntitiesToFill = null;
      m_aCaptureEntity = null;
      m_aCaptureParent = null;
      m_aCaptureLastChild = null;
      m_aCurrent = null;
      m_sPendingText = null;
      m_aElementNames.clear ();
      m_aAttrNames.clear ();
      if (m_aTextSB.capacity () > 64 * 1024)
      {
        m_aTextSB.setLength (0);
        m_aTextSB.trimToSize ();
      }
    }
  }
}
