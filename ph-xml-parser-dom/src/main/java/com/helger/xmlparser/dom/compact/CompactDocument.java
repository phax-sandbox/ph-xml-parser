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
import java.util.ArrayList;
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
import org.w3c.dom.UserDataHandler;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dom.fast.FastDOMImplementation;

/**
 * The document of the compact (memory saving) DOM. The tree is stored in parallel arrays in
 * document order, like Saxon's TinyTree. Per node there are 13 bytes:
 * <ul>
 * <li>a kind byte with flags (has children, element content whitespace),</li>
 * <li>"next": the next sibling, or for the last child of a parent <code>-1 - parent</code>, so the
 * parent of a node is found by following the next links (node objects cache it),</li>
 * <li>"alpha": for elements the index of the first attribute (-1 for none), for character data and
 * processing instructions the start in the character store, for indentation white space (newlines
 * followed by only spaces or only tabs) a negative code instead of stored characters,</li>
 * <li>"beta": for elements, entity references and processing instructions the name code, for
 * character data the length.</li>
 * </ul>
 * The first child of a node is the next index. Attributes are in their own arrays, the last one of
 * an element carries a flag. All text and attribute values live in one character store that holds
 * one byte per character as long as all characters are Latin-1. DOM node objects are created on
 * demand and cached, so that a node is always represented by the same object.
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
  // one user data entry of a node
  @NotThreadSafe ("hands out the data object of the caller")
  private static final class UserData
  {
    private final Object m_aData;
    private final UserDataHandler m_aHandler;

    UserData (@Nullable final Object aData, @Nullable final UserDataHandler aHandler)
    {
      m_aData = aData;
      m_aHandler = aHandler;
    }
  }

  static final byte K_ELEMENT = ELEMENT_NODE;
  static final byte K_TEXT = TEXT_NODE;
  static final byte K_CDATA = CDATA_SECTION_NODE;
  static final byte K_ENTITY_REFERENCE = ENTITY_REFERENCE_NODE;
  static final byte K_PI = PROCESSING_INSTRUCTION_NODE;
  static final byte K_COMMENT = COMMENT_NODE;
  static final byte K_DOCUMENT_TYPE = DOCUMENT_TYPE_NODE;
  // the DOM node type constants are all below 0x20 (KIND_MASK), so the two high bits are free for
  // flags and no extra array is needed for them
  static final byte FLAG_ECW = (byte) 0x80;
  static final byte FLAG_HAS_CHILDREN = 0x40;
  static final byte KIND_MASK = 0x1f;

  static final byte ATTR_SPECIFIED = 1;
  static final byte ATTR_ID = 2;
  static final byte ATTR_LAST = 4;

  /** Parent index of a node object that does not know its parent yet */
  static final int PARENT_UNKNOWN = -2;

  // nodes
  int m_nSize;
  byte [] m_aKind;
  int [] m_aNext;
  int [] m_aAlpha;
  int [] m_aBeta;

  // the data lengths of the processing instructions (rare), by node index in ascending order
  private int [] m_aPIIndex = new int [4];
  private int [] m_aPILength = new int [4];
  private int m_nPICount;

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
  private Map <Node, Map <String, UserData>> m_aUserData;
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
    m_aNext = new int [nCap];
    m_aAlpha = new int [nCap];
    m_aBeta = new int [nCap];
    m_aAttrName = new int [16];
    m_aAttrStart = new int [16];
    m_aAttrLen = new int [16];
    m_aAttrFlags = new byte [16];
    m_aLatin1 = new byte [Math.max (64, nCharCapacity)];
    // node 0 is the document
    m_aKind[0] = DOCUMENT_NODE;
    // the document has neither siblings nor a parent; the navigation helpers handle index 0
    // before they would follow this link
    m_aNext[0] = Integer.MIN_VALUE;
    m_aAlpha[0] = -1;
    m_aBeta[0] = -1;
    m_nSize = 1;
  }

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
    m_aNext = Arrays.copyOf (m_aNext, nNew);
    m_aAlpha = Arrays.copyOf (m_aAlpha, nNew);
    m_aBeta = Arrays.copyOf (m_aBeta, nNew);
  }

  /**
   * Adds a node; the builder links it (next, has-children flag of the parent).
   */
  int addNode (final byte nKind, final int nAlpha, final int nBeta)
  {
    if (m_nSize == m_aKind.length)
      _growNodes ();
    final int i = m_nSize++;
    m_aKind[i] = nKind;
    m_aNext[i] = -1;
    m_aAlpha[i] = nAlpha;
    m_aBeta[i] = nBeta;
    return i;
  }

  void addProcessingInstructionLength (final int nIndex, final int nLength)
  {
    // PIs are added in document order, so the index table stays sorted for the binary search in
    // getProcessingInstructionLength
    if (m_nPICount == m_aPIIndex.length)
    {
      m_aPIIndex = Arrays.copyOf (m_aPIIndex, m_nPICount * 2);
      m_aPILength = Arrays.copyOf (m_aPILength, m_nPICount * 2);
    }
    m_aPIIndex[m_nPICount] = nIndex;
    m_aPILength[m_nPICount] = nLength;
    m_nPICount++;
  }

  /**
   * Truncates the character store; only for the characters appended last.
   */
  void truncateChars (final int nNewLength)
  {
    m_nCharLen = nNewLength;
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

  char getChar (final int i)
  {
    return m_aLatin1 != null ? (char) (m_aLatin1[i] & 0xff) : m_aChars[i];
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
    m_aNext = Arrays.copyOf (m_aNext, m_nSize);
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
    m_aPIIndex = Arrays.copyOf (m_aPIIndex, m_nPICount);
    m_aPILength = Arrays.copyOf (m_aPILength, m_nPICount);
  }

  int getKind (final int i)
  {
    return m_aKind[i] & KIND_MASK;
  }

  int getFirstChildIndex (final int i)
  {
    return (m_aKind[i] & FLAG_HAS_CHILDREN) != 0 ? i + 1 : -1;
  }

  /**
   * @param i
   *        Node index
   * @return The index of the next sibling, or -1 for the last child
   */
  int getNextSiblingIndex (final int i)
  {
    final int n = m_aNext[i];
    return n >= 0 ? n : -1;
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

  /**
   * Follows the next links to the last sibling, whose next link points to the parent: linear in the
   * number of following siblings. Node objects cache the result.
   *
   * @param i
   *        Node index
   * @return The parent index, -1 for the document
   */
  int getParentIndex (final int i)
  {
    if (i == 0)
      return -1;
    int n = i;
    while (m_aNext[n] >= 0)
      n = m_aNext[n];
    return -1 - m_aNext[n];
  }

  int getPreviousSiblingIndex (final int i, final int nKnownParent)
  {
    final int nParent = nKnownParent != PARENT_UNKNOWN ? nKnownParent : getParentIndex (i);
    if (nParent < 0)
      return -1;
    // there are no previous links: walk forward from the first child (always parent + 1)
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
    // in document order the subtree is followed by the next sibling of the nearest
    // ancestor-or-self that has one; if there is none, the subtree reaches the end of the arrays
    int n = i;
    while (n > 0)
    {
      final int nNext = m_aNext[n];
      if (nNext >= 0)
        return nNext;
      // the last child: continue with the parent
      n = -1 - nNext;
    }
    return m_nSize;
  }

  /**
   * @param nElement
   *        Element index
   * @return The number of attributes of the element
   */
  int getAttrCount (final int nElement)
  {
    final int nFirst = m_aAlpha[nElement];
    if (nFirst < 0)
      return 0;
    // the attributes of an element are stored contiguously, so the flag of the last one is enough
    int n = nFirst;
    while ((m_aAttrFlags[n] & ATTR_LAST) == 0)
      n++;
    return n - nFirst + 1;
  }

  /**
   * @param i
   *        Index of a processing instruction
   * @return The length of its data
   */
  int getProcessingInstructionLength (final int i)
  {
    return m_aPILength[Arrays.binarySearch (m_aPIIndex, 0, m_nPICount, i)];
  }

  /**
   * @param nAlpha
   *        The negative alpha value of an inlined white space text node
   * @param nLen
   *        Its length
   * @return The text: newlines followed by spaces or tabs
   */
  @NonNull
  private static String _getInlineWhitespace (final int nAlpha, final int nLen)
  {
    // see getInlineWhitespaceAlpha: bit 0 of the code selects tab or space, the rest is the number
    // of newlines; the number of indentation characters follows from the length
    final int nCode = -1 - nAlpha;
    final int nNewlines = nCode >>> 1;
    final char cIndent = (nCode & 1) != 0 ? '\t' : ' ';
    final char [] aChars = new char [nLen];
    Arrays.fill (aChars, 0, nNewlines, '\n');
    Arrays.fill (aChars, nNewlines, nLen, cIndent);
    return new String (aChars);
  }

  /**
   * @param nNewlines
   *        Number of leading newlines
   * @param bTabs
   *        <code>true</code> if the rest are tabs, <code>false</code> for spaces
   * @return The alpha value of an inlined white space text node
   */
  static int getInlineWhitespaceAlpha (final int nNewlines, final boolean bTabs)
  {
    // -1 - code makes every code negative (code 0 too), so it never collides with a start index
    // in the character store
    return -1 - ((nNewlines << 1) | (bTabs ? 1 : 0));
  }

  /**
   * @param i
   *        Index of a text, CDATA or comment node
   * @return Its character data
   */
  @NonNull
  String getCharacterData (final int i)
  {
    final int nStart = m_aAlpha[i];
    if (nStart < 0)
      return _getInlineWhitespace (nStart, m_aBeta[i]);
    return getString (nStart, m_aBeta[i]);
  }

  void appendCharacterData (@NonNull final StringBuilder aSB, final int i)
  {
    final int nStart = m_aAlpha[i];
    if (nStart < 0)
      aSB.append (_getInlineWhitespace (nStart, m_aBeta[i]));
    else
      appendTo (aSB, nStart, m_aBeta[i]);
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
    return getNode (i, PARENT_UNKNOWN);
  }

  /**
   * @param i
   *        Node index, may be -1
   * @param nParent
   *        The parent index if the caller knows it, {@link #PARENT_UNKNOWN} otherwise
   * @return The node object (cached) or <code>null</code> for -1
   */
  @Nullable
  Node getNode (final int i, final int nParent)
  {
    if (i < 0)
      return null;
    if (i == 0)
      return this;
    // one cache slot per node index: the same node is always the same object, which isSameNode,
    // == comparisons and the identity based user data map rely on. Created on first use, after
    // the build, so m_nSize is final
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
        case TEXT_NODE -> new CompactText (this, i);
        case CDATA_SECTION_NODE -> new CompactCDATASection (this, i);
        case COMMENT_NODE -> new CompactComment (this, i);
        case PROCESSING_INSTRUCTION_NODE -> new CompactProcessingInstruction (this, i);
        case ENTITY_REFERENCE_NODE -> new CompactEntityReference (this, i);
        // created by the builder, as it holds the DTD data that is not in the arrays
        case DOCUMENT_TYPE_NODE -> m_aDoctype;
        default -> throw new IllegalStateException ("Unexpected node kind " + nKind);
      };
      aCache[i] = ret;
    }
    // the caller came from the parent or a sibling: hand the parent on, so that the node object
    // never has to search for it
    if (nParent != PARENT_UNKNOWN && ret instanceof final AbstractCompactTreeNode aTreeNode)
      aTreeNode.setParentIndex (nParent);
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
  Object setUserData (@NonNull final Node aNode,
                      @NonNull final String sKey,
                      @Nullable final Object aData,
                      @Nullable final UserDataHandler aHandler)
  {
    if (m_aUserData == null)
    {
      if (aData == null)
        return null;
      m_aUserData = new IdentityHashMap <> ();
    }
    Map <String, UserData> aMap = m_aUserData.get (aNode);
    if (aMap == null)
    {
      if (aData == null)
        return null;
      aMap = new HashMap <> ();
      m_aUserData.put (aNode, aMap);
    }
    final UserData aOld = aData == null ? aMap.remove (sKey) : aMap.put (sKey, new UserData (aData, aHandler));
    return aOld == null ? null : aOld.m_aData;
  }

  @Nullable
  Object getUserData (@NonNull final Node aNode, @NonNull final String sKey)
  {
    if (m_aUserData == null)
      return null;
    final Map <String, UserData> aMap = m_aUserData.get (aNode);
    if (aMap == null)
      return null;
    final UserData aUD = aMap.get (sKey);
    return aUD == null ? null : aUD.m_aData;
  }

  void callUserDataHandlers (@NonNull final Node aNode, @Nullable final Node aDst, final short nOperation)
  {
    if (m_aUserData == null)
      return;
    final Map <String, UserData> aMap = m_aUserData.get (aNode);
    if (aMap == null)
      return;
    // Iterate over a copy: a handler may set or remove user data of the source node
    for (final Map.Entry <String, UserData> aEntry : new ArrayList <> (aMap.entrySet ()))
    {
      final UserData aUD = aEntry.getValue ();
      if (aUD.m_aHandler != null)
        aUD.m_aHandler.handle (nOperation, aEntry.getKey (), aUD.m_aData, aNode, aDst);
    }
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

  public DocumentType getDoctype ()
  {
    return m_aDoctype;
  }

  public DOMImplementation getImplementation ()
  {
    // the compact DOM cannot create nodes, so documents created through the implementation are
    // mutable fast DOM documents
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
    // NOT_SUPPORTED_ERR rather than NO_MODIFICATION_ALLOWED_ERR: creating a node changes nothing,
    // but a node object can only be a view of an entry in the arrays, which are final after the build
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
    // built on the first call and never invalidated, as the document cannot change
    if (m_aIDs == null)
    {
      m_aIDs = new HashMap <> ();
      for (int n = 1; n < m_nSize; n++)
        if (getKind (n) == ELEMENT_NODE)
        {
          // without attributes nFirst is -1 and the count 0, so the loop does not run. The first
          // element in document order wins for duplicate IDs (a validity error, which does not
          // stop the parse)
          final int nFirst = m_aAlpha[n];
          final int nEnd = nFirst + getAttrCount (n);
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
    // allowed: a setting of the API, not content of the document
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
