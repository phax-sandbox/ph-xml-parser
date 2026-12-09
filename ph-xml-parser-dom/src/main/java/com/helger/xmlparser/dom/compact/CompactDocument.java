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
package com.helger.xmlparser.dom.compact;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.CDATASection;
import org.w3c.dom.Comment;
import org.w3c.dom.DOMConfiguration;
import org.w3c.dom.DOMException;
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.EntityReference;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.ProcessingInstruction;
import org.w3c.dom.Text;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dom.fast.FastDOMImplementation;

/**
 * The document of the compact (memory saving) DOM. The tree is stored in parallel arrays in
 * document order, like Saxon's TinyTree: per node a kind byte, the parent and next sibling index, a
 * name code and two data ints (for elements the first attribute index and the attribute count, for
 * character data the start and length in the shared character store). All text and attribute
 * values live in one <code>char []</code>. DOM node objects are created on demand and cached, so
 * that a node is always represented by the same object.
 * <p>
 * The document is read-only: every modification throws a {@link DOMException}
 * (NO_MODIFICATION_ALLOWED_ERR), and creating nodes is not supported. Import nodes into a mutable
 * document (e.g. from {@link #getImplementation()}) to change them.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class CompactDocument extends AbstractCompactNode implements Document
{
  static final byte K_ELEMENT = ELEMENT_NODE;
  static final byte K_TEXT = TEXT_NODE;
  static final byte K_CDATA = CDATA_SECTION_NODE;
  static final byte K_ENTITY_REFERENCE = ENTITY_REFERENCE_NODE;
  static final byte K_PI = PROCESSING_INSTRUCTION_NODE;
  static final byte K_COMMENT = COMMENT_NODE;
  static final byte K_DOCUMENT_TYPE = DOCUMENT_TYPE_NODE;
  static final byte FLAG_ECW = (byte) 0x80;
  static final byte KIND_MASK = 0x7f;

  static final byte ATTR_SPECIFIED = 1;
  static final byte ATTR_ID = 2;

  // nodes
  int m_nSize;
  byte [] m_aKind;
  int [] m_aParent;
  int [] m_aNext;
  int [] m_aName;
  int [] m_aAlpha;
  int [] m_aBeta;

  // attributes
  int m_nAttrSize;
  int [] m_aAttrName;
  int [] m_aAttrStart;
  int [] m_aAttrLen;
  byte [] m_aAttrFlags;

  // shared character store: one byte per character as long as all characters are Latin-1 (like
  // the compact strings of the JDK), inflated to one char per character on the first other one
  byte [] m_aLatin1;
  char [] m_aChars;
  int m_nCharLen;

  // name table
  CompactName [] m_aNames = new CompactName [64];
  int m_nNameCount;

  // node objects, created on demand
  private Node [] m_aNodeCache;
  private Attr [] m_aAttrCache;
  private Map <Node, Map <String, Object>> m_aUserData;
  private Map <String, Integer> m_aIDs;

  // document properties
  CompactDocumentType m_aDoctype;
  String m_sDocumentURI;
  String m_sInputEncoding;
  String m_sXmlEncoding;
  String m_sXmlVersion = "1.0";
  boolean m_bXmlStandalone;
  private boolean m_bStrictErrorChecking = true;

  CompactDocument (final int nNodeCapacity, final int nCharCapacity)
  {
    super (null, 0);
    final int nCap = Math.max (16, nNodeCapacity);
    m_aKind = new byte [nCap];
    m_aParent = new int [nCap];
    m_aNext = new int [nCap];
    m_aName = new int [nCap];
    m_aAlpha = new int [nCap];
    m_aBeta = new int [nCap];
    m_aAttrName = new int [16];
    m_aAttrStart = new int [16];
    m_aAttrLen = new int [16];
    m_aAttrFlags = new byte [16];
    m_aLatin1 = new byte [Math.max (64, nCharCapacity)];
    // node 0 is the document
    m_aKind[0] = DOCUMENT_NODE;
    m_aParent[0] = -1;
    m_aNext[0] = -1;
    m_aName[0] = -1;
    m_nSize = 1;
  }

  // ------------------------------------------------------------------------
  // Building (package private, used by CompactDomBuilder)

  int addName (@NonNull final CompactName aName)
  {
    if (m_nNameCount == m_aNames.length)
      m_aNames = Arrays.copyOf (m_aNames, m_nNameCount * 2);
    m_aNames[m_nNameCount] = aName;
    return m_nNameCount++;
  }

  private void _growNodes ()
  {
    final int nNew = m_aKind.length + (m_aKind.length >> 1) + 16;
    m_aKind = Arrays.copyOf (m_aKind, nNew);
    m_aParent = Arrays.copyOf (m_aParent, nNew);
    m_aNext = Arrays.copyOf (m_aNext, nNew);
    m_aName = Arrays.copyOf (m_aName, nNew);
    m_aAlpha = Arrays.copyOf (m_aAlpha, nNew);
    m_aBeta = Arrays.copyOf (m_aBeta, nNew);
  }

  int addNode (final byte nKind, final int nParent, final int nName, final int nAlpha, final int nBeta)
  {
    if (m_nSize == m_aKind.length)
      _growNodes ();
    final int i = m_nSize++;
    m_aKind[i] = nKind;
    m_aParent[i] = nParent;
    m_aNext[i] = -1;
    m_aName[i] = nName;
    m_aAlpha[i] = nAlpha;
    m_aBeta[i] = nBeta;
    return i;
  }

  private void _inflate (final int nMinCapacity)
  {
    final char [] aChars = new char [Math.max (m_aLatin1.length, nMinCapacity)];
    final byte [] aLatin1 = m_aLatin1;
    for (int i = 0; i < m_nCharLen; i++)
      aChars[i] = (char) (aLatin1[i] & 0xff);
    m_aChars = aChars;
    m_aLatin1 = null;
  }

  int appendChars (final char @NonNull [] aBuf, final int nOfs, final int nLen)
  {
    final int nStart = m_nCharLen;
    final int nNewLen = nStart + nLen;
    byte [] aLatin1 = m_aLatin1;
    if (aLatin1 != null)
    {
      if (nNewLen > aLatin1.length)
      {
        aLatin1 = Arrays.copyOf (aLatin1, Math.max (aLatin1.length + (aLatin1.length >> 1), nNewLen));
        m_aLatin1 = aLatin1;
      }
      int i = 0;
      while (i < nLen)
      {
        final char c = aBuf[nOfs + i];
        if (c > 0xFF)
          break;
        aLatin1[nStart + i] = (byte) c;
        i++;
      }
      if (i == nLen)
      {
        m_nCharLen = nNewLen;
        return nStart;
      }
      // a character outside Latin-1: switch to chars for good
      m_nCharLen = nStart + i;
      _inflate (nNewLen);
      System.arraycopy (aBuf, nOfs + i, m_aChars, nStart + i, nLen - i);
      m_nCharLen = nNewLen;
      return nStart;
    }
    if (nNewLen > m_aChars.length)
      m_aChars = Arrays.copyOf (m_aChars, Math.max (m_aChars.length + (m_aChars.length >> 1), nNewLen));
    System.arraycopy (aBuf, nOfs, m_aChars, nStart, nLen);
    m_nCharLen = nNewLen;
    return nStart;
  }

  /**
   * @return The index the next appended character gets
   */
  int getCharLength ()
  {
    return m_nCharLen;
  }

  void appendTo (@NonNull final StringBuilder aSB, final int nStart, final int nLen)
  {
    if (m_aLatin1 != null)
    {
      for (int i = nStart; i < nStart + nLen; i++)
        aSB.append ((char) (m_aLatin1[i] & 0xff));
    }
    else
      aSB.append (m_aChars, nStart, nLen);
  }

  int addAttribute (final int nName, final int nStart, final int nLen, final byte nFlags)
  {
    if (m_nAttrSize == m_aAttrName.length)
    {
      final int nNew = m_nAttrSize * 2;
      m_aAttrName = Arrays.copyOf (m_aAttrName, nNew);
      m_aAttrStart = Arrays.copyOf (m_aAttrStart, nNew);
      m_aAttrLen = Arrays.copyOf (m_aAttrLen, nNew);
      m_aAttrFlags = Arrays.copyOf (m_aAttrFlags, nNew);
    }
    final int i = m_nAttrSize++;
    m_aAttrName[i] = nName;
    m_aAttrStart[i] = nStart;
    m_aAttrLen[i] = nLen;
    m_aAttrFlags[i] = nFlags;
    return i;
  }

  /**
   * Trims all arrays to their used size.
   */
  void finish ()
  {
    m_aKind = Arrays.copyOf (m_aKind, m_nSize);
    m_aParent = Arrays.copyOf (m_aParent, m_nSize);
    m_aNext = Arrays.copyOf (m_aNext, m_nSize);
    m_aName = Arrays.copyOf (m_aName, m_nSize);
    m_aAlpha = Arrays.copyOf (m_aAlpha, m_nSize);
    m_aBeta = Arrays.copyOf (m_aBeta, m_nSize);
    m_aAttrName = Arrays.copyOf (m_aAttrName, m_nAttrSize);
    m_aAttrStart = Arrays.copyOf (m_aAttrStart, m_nAttrSize);
    m_aAttrLen = Arrays.copyOf (m_aAttrLen, m_nAttrSize);
    m_aAttrFlags = Arrays.copyOf (m_aAttrFlags, m_nAttrSize);
    if (m_aLatin1 != null)
      m_aLatin1 = Arrays.copyOf (m_aLatin1, m_nCharLen);
    else
      m_aChars = Arrays.copyOf (m_aChars, m_nCharLen);
    m_aNames = Arrays.copyOf (m_aNames, m_nNameCount);
  }

  // ------------------------------------------------------------------------
  // Navigation helpers

  int getKind (final int i)
  {
    return m_aKind[i] & KIND_MASK;
  }

  int getFirstChildIndex (final int i)
  {
    final int n = i + 1;
    return n < m_nSize && m_aParent[n] == i ? n : -1;
  }

  int getLastChildIndex (final int i)
  {
    int n = getFirstChildIndex (i);
    if (n < 0)
      return -1;
    while (m_aNext[n] >= 0)
      n = m_aNext[n];
    return n;
  }

  int getPreviousSiblingIndex (final int i)
  {
    final int nParent = m_aParent[i];
    if (nParent < 0)
      return -1;
    int n = nParent + 1;
    if (n == i)
      return -1;
    while (m_aNext[n] != i)
      n = m_aNext[n];
    return n;
  }

  /**
   * @param i
   *        Node index
   * @return The index after the last descendant of the node
   */
  int getSubtreeEnd (final int i)
  {
    int n = i;
    while (n >= 0)
    {
      if (m_aNext[n] >= 0)
        return m_aNext[n];
      n = m_aParent[n];
    }
    return m_nSize;
  }

  @NonNull
  String getString (final int nStart, final int nLen)
  {
    if (m_aLatin1 != null)
      return new String (m_aLatin1, nStart, nLen, StandardCharsets.ISO_8859_1);
    return new String (m_aChars, nStart, nLen);
  }

  @NonNull
  CompactName getNameEntry (final int nCode)
  {
    return m_aNames[nCode];
  }

  /**
   * @param i
   *        Node index, may be -1
   * @return The node object (cached) or <code>null</code> for -1
   */
  @Nullable
  Node getNode (final int i)
  {
    if (i < 0)
      return null;
    if (i == 0)
      return this;
    Node [] aCache = m_aNodeCache;
    if (aCache == null)
    {
      aCache = new Node [m_nSize];
      m_aNodeCache = aCache;
    }
    Node ret = aCache[i];
    if (ret == null)
    {
      final byte nKind = m_aKind[i];
      ret = switch (nKind & KIND_MASK)
      {
        case ELEMENT_NODE -> new CompactElement (this, i);
        case TEXT_NODE -> new CompactText (this, i, (nKind & FLAG_ECW) != 0);
        case CDATA_SECTION_NODE -> new CompactCDATASection (this, i);
        case COMMENT_NODE -> new CompactComment (this, i);
        case PROCESSING_INSTRUCTION_NODE -> new CompactProcessingInstruction (this, i);
        case ENTITY_REFERENCE_NODE -> new CompactEntityReference (this, i);
        case DOCUMENT_TYPE_NODE -> m_aDoctype;
        default -> throw new IllegalStateException ("Unexpected node kind " + nKind);
      };
      aCache[i] = ret;
    }
    return ret;
  }

  @NonNull
  Attr getAttr (final int nAttrIndex, final int nOwner)
  {
    Attr [] aCache = m_aAttrCache;
    if (aCache == null)
    {
      aCache = new Attr [m_nAttrSize];
      m_aAttrCache = aCache;
    }
    Attr ret = aCache[nAttrIndex];
    if (ret == null)
    {
      ret = new CompactAttr (this, nAttrIndex, nOwner);
      aCache[nAttrIndex] = ret;
    }
    return ret;
  }

  @Nullable
  Object setUserData (@NonNull final Node aNode, @NonNull final String sKey, @Nullable final Object aData)
  {
    if (m_aUserData == null)
    {
      if (aData == null)
        return null;
      m_aUserData = new IdentityHashMap <> ();
    }
    Map <String, Object> aMap = m_aUserData.get (aNode);
    if (aMap == null)
    {
      if (aData == null)
        return null;
      aMap = new HashMap <> ();
      m_aUserData.put (aNode, aMap);
    }
    return aData == null ? aMap.remove (sKey) : aMap.put (sKey, aData);
  }

  @Nullable
  Object getUserData (@NonNull final Node aNode, @NonNull final String sKey)
  {
    if (m_aUserData == null)
      return null;
    final Map <String, Object> aMap = m_aUserData.get (aNode);
    return aMap == null ? null : aMap.get (sKey);
  }

  /**
   * @return The number of nodes in the tree (document node included, attributes excluded). For
   *         tests and statistics.
   */
  public int getNodeCount ()
  {
    return m_nSize;
  }

  /**
   * @return The number of characters in the shared character store. For statistics.
   */
  public int getCharacterCount ()
  {
    return m_nCharLen;
  }

  // ------------------------------------------------------------------------
  // Node

  public String getNodeName ()
  {
    return "#document";
  }

  public short getNodeType ()
  {
    return DOCUMENT_NODE;
  }

  @Override
  public Node getParentNode ()
  {
    return null;
  }

  @Override
  public Node getNextSibling ()
  {
    return null;
  }

  @Override
  public Node getPreviousSibling ()
  {
    return null;
  }

  @Override
  public Document getOwnerDocument ()
  {
    return null;
  }

  @Override
  public String getTextContent () throws DOMException
  {
    return null;
  }

  @Override
  public String getBaseURI ()
  {
    return m_sDocumentURI;
  }

  // ------------------------------------------------------------------------
  // Document

  public DocumentType getDoctype ()
  {
    return m_aDoctype;
  }

  public DOMImplementation getImplementation ()
  {
    return FastDOMImplementation.getInstance ();
  }

  public Element getDocumentElement ()
  {
    for (int n = getFirstChildIndex (0); n >= 0; n = m_aNext[n])
      if (getKind (n) == ELEMENT_NODE)
        return (Element) getNode (n);
    return null;
  }

  public Element createElement (final String sTagName) throws DOMException
  {
    throw notSupported ("createElement");
  }

  public DocumentFragment createDocumentFragment ()
  {
    throw notSupported ("createDocumentFragment");
  }

  public Text createTextNode (final String sData)
  {
    throw notSupported ("createTextNode");
  }

  public Comment createComment (final String sData)
  {
    throw notSupported ("createComment");
  }

  public CDATASection createCDATASection (final String sData) throws DOMException
  {
    throw notSupported ("createCDATASection");
  }

  public ProcessingInstruction createProcessingInstruction (final String sTarget, final String sData) throws DOMException
  {
    throw notSupported ("createProcessingInstruction");
  }

  public Attr createAttribute (final String sName) throws DOMException
  {
    throw notSupported ("createAttribute");
  }

  public EntityReference createEntityReference (final String sName) throws DOMException
  {
    throw notSupported ("createEntityReference");
  }

  public NodeList getElementsByTagName (final String sTagName)
  {
    return CompactElement.getElementsByTagName (this, 0, sTagName);
  }

  public Node importNode (final Node aImportedNode, final boolean bDeep) throws DOMException
  {
    throw notSupported ("importNode");
  }

  public Element createElementNS (final String sNamespaceURI, final String sQualifiedName) throws DOMException
  {
    throw notSupported ("createElementNS");
  }

  public Attr createAttributeNS (final String sNamespaceURI, final String sQualifiedName) throws DOMException
  {
    throw notSupported ("createAttributeNS");
  }

  public NodeList getElementsByTagNameNS (final String sNamespaceURI, final String sLocalName)
  {
    return CompactElement.getElementsByTagNameNS (this, 0, sNamespaceURI, sLocalName);
  }

  public Element getElementById (final String sElementId)
  {
    if (sElementId == null)
      return null;
    if (m_aIDs == null)
    {
      m_aIDs = new HashMap <> ();
      for (int n = 1; n < m_nSize; n++)
        if (getKind (n) == ELEMENT_NODE)
        {
          final int nFirst = m_aAlpha[n];
          final int nEnd = nFirst + m_aBeta[n];
          for (int a = nFirst; a < nEnd; a++)
            if ((m_aAttrFlags[a] & ATTR_ID) != 0)
              m_aIDs.putIfAbsent (getString (m_aAttrStart[a], m_aAttrLen[a]), Integer.valueOf (n));
        }
    }
    final Integer aIndex = m_aIDs.get (sElementId);
    return aIndex == null ? null : (Element) getNode (aIndex.intValue ());
  }

  public String getInputEncoding ()
  {
    return m_sInputEncoding;
  }

  public String getXmlEncoding ()
  {
    return m_sXmlEncoding;
  }

  public boolean getXmlStandalone ()
  {
    return m_bXmlStandalone;
  }

  public void setXmlStandalone (final boolean bXmlStandalone) throws DOMException
  {
    throw readOnly ();
  }

  public String getXmlVersion ()
  {
    return m_sXmlVersion;
  }

  public void setXmlVersion (final String sXmlVersion) throws DOMException
  {
    throw readOnly ();
  }

  public boolean getStrictErrorChecking ()
  {
    return m_bStrictErrorChecking;
  }

  public void setStrictErrorChecking (final boolean bStrictErrorChecking)
  {
    m_bStrictErrorChecking = bStrictErrorChecking;
  }

  public String getDocumentURI ()
  {
    return m_sDocumentURI;
  }

  public void setDocumentURI (final String sDocumentURI)
  {
    throw readOnly ();
  }

  public Node adoptNode (final Node aSource) throws DOMException
  {
    throw readOnly ();
  }

  public DOMConfiguration getDomConfig ()
  {
    return CompactDOMConfiguration.INSTANCE;
  }

  public void normalizeDocument ()
  {
    // Nothing to do: normalised by construction and read-only
  }

  public Node renameNode (final Node aNode, final String sNamespaceURI, final String sQualifiedName) throws DOMException
  {
    throw readOnly ();
  }
}
