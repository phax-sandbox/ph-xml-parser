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
package com.helger.xmlparser.dom;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.Entity;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.Notation;
import org.w3c.dom.Text;

import com.helger.annotation.concurrent.GuardedBy;
import com.helger.annotation.concurrent.ThreadSafe;


/**
 * Generic, read-only DOM Level 3 Core algorithms that only use the plain {@link Node} interfaces.
 * They are shared by the fast and the compact DOM flavour. All tree walks are iterative, so the
 * nesting depth of the input does not limit them.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class DomAlgorithms
{
  private static final String XMLNS_NS_URI = XMLConstants.XMLNS_ATTRIBUTE_NS_URI;

  // Tie-break numbers for disconnected roots with the same identity hash code; weak keys, so the
  // roots can still be collected. Only filled on such a collision, which is rare.
  private static final Map <Node, Long> TIE_BREAK = new WeakHashMap <> ();
  @GuardedBy ("TIE_BREAK")
  private static long s_nNextTieBreak = 0;

  private DomAlgorithms ()
  {}

  @Nullable
  private static Node _getNextInPreorderSkippingChildren (@NonNull final Node aNode, @NonNull final Node aRoot)
  {
    // Climb until a node below aRoot has a next sibling; the walk never leaves the subtree of aRoot
    Node aCur = aNode;
    while (aCur != null && aCur != aRoot)
    {
      final Node aSibling = aCur.getNextSibling ();
      if (aSibling != null)
        return aSibling;
      aCur = aCur.getParentNode ();
    }
    return null;
  }

  @NonNull
  private static String _getDescendantText (@NonNull final Node aRoot)
  {
    final Node aFirst = aRoot.getFirstChild ();
    if (aFirst == null)
      return "";
    if (aFirst.getNextSibling () == null)
    {
      // Fast path: exactly one text child
      final short nType = aFirst.getNodeType ();
      if (nType == Node.TEXT_NODE || nType == Node.CDATA_SECTION_NODE)
        return aFirst.getNodeValue ();
    }
    final StringBuilder aSB = new StringBuilder ();
    Node aCur = aFirst;
    while (aCur != null)
    {
      final short nType = aCur.getNodeType ();
      if (nType == Node.TEXT_NODE || nType == Node.CDATA_SECTION_NODE)
        aSB.append (aCur.getNodeValue ());
      else
        if (nType == Node.ELEMENT_NODE || nType == Node.ENTITY_REFERENCE_NODE)
        {
          // Descend; comments and processing instructions contribute nothing and are skipped
          final Node aChild = aCur.getFirstChild ();
          if (aChild != null)
          {
            aCur = aChild;
            continue;
          }
        }
      aCur = _getNextInPreorderSkippingChildren (aCur, aRoot);
    }
    return aSB.toString ();
  }

  /**
   * Returns the text content as defined by DOM Level 3 <code>Node.textContent</code>.
   *
   * @param aNode
   *        The node. May not be <code>null</code>.
   * @return The concatenated text of all descendant text nodes (without comments and processing
   *         instructions) for elements, entities, entity references and document fragments; the
   *         node value for text, CDATA, comment, processing instruction and attribute nodes;
   *         <code>null</code> for documents, document types and notations.
   */
  @Nullable
  public static String getTextContent (@NonNull final Node aNode)
  {
    switch (aNode.getNodeType ())
    {
      case Node.ELEMENT_NODE:
      case Node.ENTITY_NODE:
      case Node.ENTITY_REFERENCE_NODE:
      case Node.DOCUMENT_FRAGMENT_NODE:
        return _getDescendantText (aNode);
      case Node.TEXT_NODE:
      case Node.CDATA_SECTION_NODE:
      case Node.COMMENT_NODE:
      case Node.PROCESSING_INSTRUCTION_NODE:
      case Node.ATTRIBUTE_NODE:
        return aNode.getNodeValue ();
      default:
        return null;
    }
  }

  @Nullable
  private static String _emptyToNull (@Nullable final String s)
  {
    return s == null || s.isEmpty () ? null : s;
  }

  /**
   * @return The nearest ancestor element, passing through entity references only.
   */
  @Nullable
  private static Node _getAncestorElement (@NonNull final Node aNode)
  {
    Node aParent = aNode.getParentNode ();
    while (aParent != null)
    {
      final short nType = aParent.getNodeType ();
      if (nType == Node.ELEMENT_NODE)
        return aParent;
      if (nType != Node.ENTITY_REFERENCE_NODE)
        return null;
      aParent = aParent.getParentNode ();
    }
    return null;
  }

  /**
   * @return The element the namespace lookup algorithms of DOM Level 3 Appendix B start with.
   */
  @Nullable
  private static Node _getStartElement (@NonNull final Node aNode)
  {
    switch (aNode.getNodeType ())
    {
      case Node.ELEMENT_NODE:
        return aNode;
      case Node.DOCUMENT_NODE:
        return ((Document) aNode).getDocumentElement ();
      case Node.ENTITY_NODE:
      case Node.NOTATION_NODE:
      case Node.DOCUMENT_TYPE_NODE:
      case Node.DOCUMENT_FRAGMENT_NODE:
        return null;
      case Node.ATTRIBUTE_NODE:
        return ((Attr) aNode).getOwnerElement ();
      default:
        return _getAncestorElement (aNode);
    }
  }

  /**
   * Looks up the namespace URI bound to a prefix (DOM Level 3 Appendix B.4).
   *
   * @param aNode
   *        The node to start with. May not be <code>null</code>.
   * @param sPrefix
   *        The prefix; <code>null</code> for the default namespace. The empty string is compared as
   *        a prefix, as in the algorithm of B.4 (only <code>null</code> stands for the default
   *        namespace), so it finds nothing.
   * @return The namespace URI or <code>null</code> if none is bound.
   */
  @Nullable
  public static String lookupNamespaceURI (@NonNull final Node aNode, @Nullable final String sPrefix)
  {
    if (sPrefix != null && sPrefix.isEmpty ())
      return null;
    final String sRealPrefix = sPrefix;
    Node aElement = _getStartElement (aNode);
    while (aElement != null)
    {
      // The element's own name binds its prefix as well, even without a matching xmlns attribute
      final String sElementNS = aElement.getNamespaceURI ();
      if (sElementNS != null && Objects.equals (sRealPrefix, _emptyToNull (aElement.getPrefix ())))
        return sElementNS;
      final NamedNodeMap aAttrs = aElement.getAttributes ();
      if (aAttrs != null)
      {
        final int nCount = aAttrs.getLength ();
        for (int i = 0; i < nCount; i++)
        {
          final Node aAttr = aAttrs.item (i);
          if (XMLNS_NS_URI.equals (aAttr.getNamespaceURI ()))
          {
            final String sAttrPrefix = _emptyToNull (aAttr.getPrefix ());
            final String sLocalName = aAttr.getLocalName ();
            // The default namespace is declared by xmlns, a prefix p by xmlns:p
            final boolean bMatch = sRealPrefix == null ? sAttrPrefix == null && "xmlns".equals (sLocalName)
                                                       : "xmlns".equals (sAttrPrefix) &&
                                                         sRealPrefix.equals (sLocalName);
            // xmlns="" undeclares the default namespace
            if (bMatch)
              return _emptyToNull (aAttr.getNodeValue ());
          }
        }
      }
      aElement = _getAncestorElement (aElement);
    }
    return null;
  }

  /**
   * Looks up a prefix bound to a namespace URI (DOM Level 3 Appendix B.2).
   *
   * @param aNode
   *        The node to start with. May not be <code>null</code>.
   * @param sNamespaceURI
   *        The namespace URI to look for.
   * @return A prefix or <code>null</code> if none is found.
   */
  @Nullable
  public static String lookupPrefix (@NonNull final Node aNode, @Nullable final String sNamespaceURI)
  {
    if (sNamespaceURI == null || sNamespaceURI.isEmpty ())
      return null;
    final Node aOriginal = _getStartElement (aNode);
    Node aElement = aOriginal;
    while (aElement != null)
    {
      final String sElementPrefix = _emptyToNull (aElement.getPrefix ());
      // A prefix found on an ancestor only counts if no element closer to the start rebinds it to
      // another URI, hence the lookup back from the original element
      if (sElementPrefix != null &&
          sNamespaceURI.equals (aElement.getNamespaceURI ()) &&
          sNamespaceURI.equals (lookupNamespaceURI (aOriginal, sElementPrefix)))
        return sElementPrefix;
      final NamedNodeMap aAttrs = aElement.getAttributes ();
      if (aAttrs != null)
      {
        final int nCount = aAttrs.getLength ();
        for (int i = 0; i < nCount; i++)
        {
          final Node aAttr = aAttrs.item (i);
          if (XMLNS_NS_URI.equals (aAttr.getNamespaceURI ()) &&
              "xmlns".equals (aAttr.getPrefix ()) &&
              sNamespaceURI.equals (aAttr.getNodeValue ()))
          {
            final String sLocalName = aAttr.getLocalName ();
            if (sNamespaceURI.equals (lookupNamespaceURI (aOriginal, sLocalName)))
              return sLocalName;
          }
        }
      }
      aElement = _getAncestorElement (aElement);
    }
    return null;
  }

  /**
   * Checks whether a namespace URI is the default namespace (DOM Level 3 Appendix B.3).
   *
   * @param aNode
   *        The node to start with. May not be <code>null</code>.
   * @param sNamespaceURI
   *        The namespace URI to check. <code>null</code> or empty for no namespace.
   * @return <code>true</code> if it is the default namespace in scope of the node.
   */
  public static boolean isDefaultNamespace (@NonNull final Node aNode, @Nullable final String sNamespaceURI)
  {
    final String sRealNS = _emptyToNull (sNamespaceURI);
    Node aElement = _getStartElement (aNode);
    while (aElement != null)
    {
      // An unprefixed element is in the default namespace in scope, so it answers the question
      if (_emptyToNull (aElement.getPrefix ()) == null)
        return Objects.equals (sRealNS, aElement.getNamespaceURI ());
      final NamedNodeMap aAttrs = aElement.getAttributes ();
      if (aAttrs != null)
      {
        final int nCount = aAttrs.getLength ();
        for (int i = 0; i < nCount; i++)
        {
          final Node aAttr = aAttrs.item (i);
          if (XMLNS_NS_URI.equals (aAttr.getNamespaceURI ()) &&
              _emptyToNull (aAttr.getPrefix ()) == null &&
              "xmlns".equals (aAttr.getLocalName ()))
            return Objects.equals (sRealNS, _emptyToNull (aAttr.getNodeValue ()));
        }
      }
      aElement = _getAncestorElement (aElement);
    }
    return false;
  }

  private static boolean _isEqualNamedNodeMap (@Nullable final NamedNodeMap a, @Nullable final NamedNodeMap b)
  {
    final int nLenA = a == null ? 0 : a.getLength ();
    final int nLenB = b == null ? 0 : b.getLength ();
    if (nLenA != nLenB)
      return false;
    for (int i = 0; i < nLenA; i++)
    {
      // Look up by name: the order of entities and notations in the two maps does not matter
      final Node aItem = a.item (i);
      final Node aOther = b.getNamedItem (aItem.getNodeName ());
      if (aOther == null || !isEqualNode (aItem, aOther))
        return false;
    }
    return true;
  }

  private static boolean _isEqualShallow (@NonNull final Node a, @NonNull final Node b)
  {
    final short nType = a.getNodeType ();
    if (nType != b.getNodeType ())
      return false;
    if (!Objects.equals (a.getNodeName (), b.getNodeName ()) ||
        !Objects.equals (a.getLocalName (), b.getLocalName ()) ||
        !Objects.equals (a.getNamespaceURI (), b.getNamespaceURI ()) ||
        !Objects.equals (a.getPrefix (), b.getPrefix ()) ||
        !Objects.equals (a.getNodeValue (), b.getNodeValue ()))
      return false;
    switch (nType)
    {
      case Node.ELEMENT_NODE:
      {
        final NamedNodeMap aAttrsA = a.getAttributes ();
        final NamedNodeMap aAttrsB = b.getAttributes ();
        final int nLen = aAttrsA == null ? 0 : aAttrsA.getLength ();
        if (nLen != (aAttrsB == null ? 0 : aAttrsB.getLength ()))
          return false;
        for (int i = 0; i < nLen; i++)
        {
          final Node aAttrA = aAttrsA.item (i);
          final String sLocalName = aAttrA.getLocalName ();
          final Node aAttrB = sLocalName != null ? aAttrsB.getNamedItemNS (aAttrA.getNamespaceURI (), sLocalName)
                                                 : aAttrsB.getNamedItem (aAttrA.getNodeName ());
          // Attributes are compared by their value; their children are not materialised
          if (aAttrB == null || !_isEqualShallow (aAttrA, aAttrB))
            return false;
        }
        return true;
      }
      case Node.DOCUMENT_TYPE_NODE:
      {
        final DocumentType aDTA = (DocumentType) a;
        final DocumentType aDTB = (DocumentType) b;
        return Objects.equals (aDTA.getPublicId (), aDTB.getPublicId ()) &&
               Objects.equals (aDTA.getSystemId (), aDTB.getSystemId ()) &&
               Objects.equals (aDTA.getInternalSubset (), aDTB.getInternalSubset ()) &&
               _isEqualNamedNodeMap (aDTA.getEntities (), aDTB.getEntities ()) &&
               _isEqualNamedNodeMap (aDTA.getNotations (), aDTB.getNotations ());
      }
      case Node.ENTITY_NODE:
      {
        final Entity aEA = (Entity) a;
        final Entity aEB = (Entity) b;
        return Objects.equals (aEA.getPublicId (), aEB.getPublicId ()) &&
               Objects.equals (aEA.getSystemId (), aEB.getSystemId ()) &&
               Objects.equals (aEA.getNotationName (), aEB.getNotationName ());
      }
      case Node.NOTATION_NODE:
      {
        final Notation aNA = (Notation) a;
        final Notation aNB = (Notation) b;
        return Objects.equals (aNA.getPublicId (), aNB.getPublicId ()) &&
               Objects.equals (aNA.getSystemId (), aNB.getSystemId ());
      }
      default:
        return true;
    }
  }

  /**
   * Compares two nodes for equality as defined by DOM Level 3 <code>Node.isEqualNode</code>: same
   * type, names, namespace, prefix and value, equal attributes (in any order), equal children (in
   * order) and for document types equal public ID, system ID, internal subset, entities and
   * notations. Attributes are compared by their value only.
   *
   * @param a
   *        First node. May be <code>null</code>.
   * @param b
   *        Second node. May be <code>null</code>.
   * @return <code>true</code> if both are equal
   */
  public static boolean isEqualNode (@Nullable final Node a, @Nullable final Node b)
  {
    if (a == b)
      return true;
    if (a == null || b == null)
      return false;
    if (!_isEqualShallow (a, b))
      return false;
    // The value of an attribute was compared above; its children are not compared
    if (a.getNodeType () == Node.ATTRIBUTE_NODE)
      return true;
    // Walk both trees in lock step
    Node aParentA = a;
    Node aParentB = b;
    Node aCurA = a.getFirstChild ();
    Node aCurB = b.getFirstChild ();
    while (true)
    {
      if (aCurA == null || aCurB == null)
      {
        // Both child lists must end at the same time
        if (aCurA != aCurB)
          return false;
        if (aParentA == a)
          return true;
        // Continue with the next siblings of the nodes whose children are done
        aCurA = aParentA.getNextSibling ();
        aCurB = aParentB.getNextSibling ();
        aParentA = aParentA.getParentNode ();
        aParentB = aParentB.getParentNode ();
        continue;
      }
      if (!_isEqualShallow (aCurA, aCurB))
        return false;
      aParentA = aCurA;
      aParentB = aCurB;
      aCurA = aCurA.getFirstChild ();
      aCurB = aCurB.getFirstChild ();
    }
  }

  @Nullable
  private static Node _getContainer (@NonNull final Node aNode)
  {
    switch (aNode.getNodeType ())
    {
      case Node.ATTRIBUTE_NODE:
        return ((Attr) aNode).getOwnerElement ();
      case Node.ENTITY_NODE:
      case Node.NOTATION_NODE:
      {
        final Document aDoc = aNode.getOwnerDocument ();
        return aDoc == null ? null : aDoc.getDoctype ();
      }
      default:
        return aNode.getParentNode ();
    }
  }

  @NonNull
  private static List <Node> _getContainerChain (@NonNull final Node aNode)
  {
    // From the node up to its root (the last entry)
    final List <Node> ret = new ArrayList <> ();
    Node aCur = aNode;
    while (aCur != null)
    {
      ret.add (aCur);
      aCur = _getContainer (aCur);
    }
    return ret;
  }

  private static int _indexInMap (@Nullable final NamedNodeMap aMap, @NonNull final Node aNode)
  {
    if (aMap != null)
    {
      final int nLen = aMap.getLength ();
      for (int i = 0; i < nLen; i++)
        if (aMap.item (i) == aNode)
          return i;
    }
    return -1;
  }

  private static int _indexInDoctype (@NonNull final DocumentType aDocType, @NonNull final Node aNode)
  {
    // Entities are ordered before notations
    final NamedNodeMap aEntities = aDocType.getEntities ();
    if (aNode.getNodeType () == Node.ENTITY_NODE)
      return _indexInMap (aEntities, aNode);
    return (aEntities == null ? 0 : aEntities.getLength ()) + _indexInMap (aDocType.getNotations (), aNode);
  }

  /**
   * Compares two different nodes contained in the same node.
   *
   * @return {@link Node#DOCUMENT_POSITION_FOLLOWING} if b follows a, else
   *         {@link Node#DOCUMENT_POSITION_PRECEDING}, possibly combined with
   *         {@link Node#DOCUMENT_POSITION_IMPLEMENTATION_SPECIFIC}
   */
  private static int _compareInContainer (@NonNull final Node aContainer, @NonNull final Node a, @NonNull final Node b)
  {
    final boolean bAttrA = a.getNodeType () == Node.ATTRIBUTE_NODE;
    final boolean bAttrB = b.getNodeType () == Node.ATTRIBUTE_NODE;
    if (bAttrA && bAttrB)
    {
      // Attributes are unordered, so their order by map index is implementation specific
      final NamedNodeMap aAttrs = aContainer.getAttributes ();
      final boolean bFollowing = _indexInMap (aAttrs, a) < _indexInMap (aAttrs, b);
      return Node.DOCUMENT_POSITION_IMPLEMENTATION_SPECIFIC |
             (bFollowing ? Node.DOCUMENT_POSITION_FOLLOWING : Node.DOCUMENT_POSITION_PRECEDING);
    }
    // Attributes precede the children of their element
    if (bAttrA)
      return Node.DOCUMENT_POSITION_FOLLOWING;
    if (bAttrB)
      return Node.DOCUMENT_POSITION_PRECEDING;
    if (aContainer.getNodeType () == Node.DOCUMENT_TYPE_NODE)
    {
      final DocumentType aDocType = (DocumentType) aContainer;
      final boolean bFollowing = _indexInDoctype (aDocType, a) < _indexInDoctype (aDocType, b);
      return Node.DOCUMENT_POSITION_IMPLEMENTATION_SPECIFIC |
             (bFollowing ? Node.DOCUMENT_POSITION_FOLLOWING : Node.DOCUMENT_POSITION_PRECEDING);
    }
    // Two children of the same node: b follows a if it is reached through the next siblings of a
    Node aCur = a.getNextSibling ();
    while (aCur != null)
    {
      if (aCur == b)
        return Node.DOCUMENT_POSITION_FOLLOWING;
      aCur = aCur.getNextSibling ();
    }
    return Node.DOCUMENT_POSITION_PRECEDING;
  }

  private static long _getTieBreak (@NonNull final Node aRoot)
  {
    synchronized (TIE_BREAK)
    {
      Long aValue = TIE_BREAK.get (aRoot);
      if (aValue == null)
      {
        aValue = Long.valueOf (s_nNextTieBreak++);
        TIE_BREAK.put (aRoot, aValue);
      }
      return aValue.longValue ();
    }
  }

  /**
   * Compares the document position of two nodes as defined by DOM Level 3
   * <code>Node.compareDocumentPosition</code>. Attributes are contained in their owner element and
   * precede its children; entities and notations are contained in the document type. The order of
   * disconnected nodes is implementation specific but consistent (based on the identity hash codes
   * of the tree roots).
   *
   * @param aThis
   *        The reference node. May not be <code>null</code>.
   * @param aOther
   *        The node to compare with. May not be <code>null</code>.
   * @return The position of aOther relative to aThis as a bit mask.
   */
  public static short compareDocumentPosition (@NonNull final Node aThis, @NonNull final Node aOther)
  {
    Objects.requireNonNull (aOther, "Other");
    if (aThis == aOther)
      return 0;
    final List <Node> aChainThis = _getContainerChain (aThis);
    final List <Node> aChainOther = _getContainerChain (aOther);
    int i = aChainThis.size () - 1;
    int j = aChainOther.size () - 1;
    final Node aRootThis = aChainThis.get (i);
    final Node aRootOther = aChainOther.get (j);
    if (aRootThis != aRootOther)
    {
      // Disconnected: the order only has to be consistent, so it is derived from the roots' identity
      final int nHashThis = System.identityHashCode (aRootThis);
      final int nHashOther = System.identityHashCode (aRootOther);
      final boolean bFollowing;
      if (nHashThis != nHashOther)
        bFollowing = nHashThis < nHashOther;
      else
      {
        // same identity hash code: a number given out once per root keeps the order consistent
        bFollowing = _getTieBreak (aRootThis) < _getTieBreak (aRootOther);
      }
      return (short) (Node.DOCUMENT_POSITION_DISCONNECTED |
                      Node.DOCUMENT_POSITION_IMPLEMENTATION_SPECIFIC |
                      (bFollowing ? Node.DOCUMENT_POSITION_FOLLOWING : Node.DOCUMENT_POSITION_PRECEDING));
    }
    // Drop the common containers from the root end; afterwards index i + 1 (= j + 1) is the deepest
    // common container, and i and j are the different children of it on the way to both nodes
    while (i >= 0 && j >= 0 && aChainThis.get (i) == aChainOther.get (j))
    {
      i--;
      j--;
    }
    if (i < 0)
    {
      // aThis is a container of aOther
      return Node.DOCUMENT_POSITION_CONTAINED_BY | Node.DOCUMENT_POSITION_FOLLOWING;
    }
    if (j < 0)
    {
      // aOther is a container of aThis
      return Node.DOCUMENT_POSITION_CONTAINS | Node.DOCUMENT_POSITION_PRECEDING;
    }
    return (short) _compareInContainer (aChainThis.get (i + 1), aChainThis.get (i), aChainOther.get (j));
  }

  private static boolean _isTextType (final short nType)
  {
    return nType == Node.TEXT_NODE || nType == Node.CDATA_SECTION_NODE;
  }

  /**
   * @return The logically adjacent preceding text node (passing into and out of entity references)
   *         or <code>null</code>.
   */
  @Nullable
  private static Node _getPreviousLogicalText (@NonNull final Node aNode)
  {
    Node aContext = aNode;
    Node aCandidate = aNode.getPreviousSibling ();
    while (true)
    {
      if (aCandidate == null)
      {
        // Start of the content of an entity reference: continue before the entity reference
        final Node aParent = aContext.getParentNode ();
        if (aParent == null || aParent.getNodeType () != Node.ENTITY_REFERENCE_NODE)
          return null;
        aContext = aParent;
        aCandidate = aParent.getPreviousSibling ();
        continue;
      }
      final short nType = aCandidate.getNodeType ();
      if (_isTextType (nType))
        return aCandidate;
      if (nType != Node.ENTITY_REFERENCE_NODE)
        return null;
      // Enter the entity reference from its end; an empty one is passed over
      final Node aLast = aCandidate.getLastChild ();
      if (aLast != null)
        aCandidate = aLast;
      else
      {
        aContext = aCandidate;
        aCandidate = aCandidate.getPreviousSibling ();
      }
    }
  }

  /**
   * @return The logically adjacent following text node (passing into and out of entity references)
   *         or <code>null</code>.
   */
  @Nullable
  private static Node _getNextLogicalText (@NonNull final Node aNode)
  {
    Node aContext = aNode;
    Node aCandidate = aNode.getNextSibling ();
    while (true)
    {
      if (aCandidate == null)
      {
        // End of the content of an entity reference: continue after the entity reference
        final Node aParent = aContext.getParentNode ();
        if (aParent == null || aParent.getNodeType () != Node.ENTITY_REFERENCE_NODE)
          return null;
        aContext = aParent;
        aCandidate = aParent.getNextSibling ();
        continue;
      }
      final short nType = aCandidate.getNodeType ();
      if (_isTextType (nType))
        return aCandidate;
      if (nType != Node.ENTITY_REFERENCE_NODE)
        return null;
      // Enter the entity reference from its start; an empty one is passed over
      final Node aFirst = aCandidate.getFirstChild ();
      if (aFirst != null)
        aCandidate = aFirst;
      else
      {
        aContext = aCandidate;
        aCandidate = aCandidate.getNextSibling ();
      }
    }
  }

  /**
   * Returns the text of all text nodes logically adjacent to the passed one (DOM Level 3
   * <code>Text.wholeText</code>), in document order. Entity references are entered and left;
   * elements, comments and processing instructions end the range.
   *
   * @param aText
   *        The text node. May not be <code>null</code>.
   * @return The concatenated text. Never <code>null</code>.
   */
  @NonNull
  public static String getWholeText (@NonNull final Text aText)
  {
    // Go back to the first logically adjacent text node, then collect forwards in document order
    Node aFirst = aText;
    Node aPrev;
    while ((aPrev = _getPreviousLogicalText (aFirst)) != null)
      aFirst = aPrev;
    Node aNext = _getNextLogicalText (aFirst);
    if (aNext == null)
      return aFirst.getNodeValue ();
    final StringBuilder aSB = new StringBuilder (aFirst.getNodeValue ());
    while (aNext != null)
    {
      aSB.append (aNext.getNodeValue ());
      aNext = _getNextLogicalText (aNext);
    }
    return aSB.toString ();
  }

  /**
   * Computes the base URI of an element as DOM Level 3 Core <code>Node.baseURI</code> describes:
   * the <code>xml:base</code> attributes of the element and its ancestors, resolved from the
   * outermost relative one inwards against the first absolute one or the document URI.
   *
   * @param aElement
   *        The element. May not be <code>null</code>.
   * @return The base URI or <code>null</code> if there is none
   */
  @Nullable
  public static String getElementBaseURI (@NonNull final Element aElement)
  {
    // collect the xml:base values up to an absolute one or the document (iterative, like all walks
    // here)
    final List <String> aBases = new ArrayList <> ();
    String sBase = null;
    Node aCur = aElement;
    while (aCur != null)
    {
      if (aCur instanceof final Element aCurElement)
      {
        // by qualified name: also without namespace processing, as in the fast DOM
        final Attr aXmlBase = aCurElement.getAttributeNode ("xml:base");
        if (aXmlBase != null)
        {
          final String sXmlBase = aXmlBase.getValue ();
          if (DomUriHelper.isAbsolute (sXmlBase))
          {
            sBase = sXmlBase;
            break;
          }
          aBases.add (sXmlBase);
        }
      }
      else
        if (aCur instanceof final Document aDoc)
        {
          sBase = aDoc.getDocumentURI ();
          break;
        }
      aCur = aCur.getParentNode ();
    }
    for (int i = aBases.size () - 1; i >= 0; i--)
      sBase = DomUriHelper.resolve (sBase, aBases.get (i));
    return sBase;
  }
}
