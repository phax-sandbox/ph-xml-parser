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

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;
import org.w3c.dom.Attr;
import org.w3c.dom.CDATASection;
import org.w3c.dom.CharacterData;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.Text;
import org.xml.sax.InputSource;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.dom.DomPropertyTest;
import com.helger.xmlparser.dom.PhXmlDocumentBuilderFactory;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.sax.RandomXmlGenerator;

/**
 * Property based tests of the mutable (fast) DOM against the JDK DOM as the reference for DOM Level
 * 3 Core: a random document is parsed by both, then the same random sequence of operations
 * (structure changes, attributes, character data, namespace lookups, document position, equality)
 * is applied to both. Every operation must give the same result or raise a {@link DOMException}
 * with the same code, and the trees must stay equal.
 *
 * @author Philip Helger
 */
public final class FastDomMutationPropertyTest
{
  private static final String [] NAMESPACES = { null,
                                                "",
                                                "urn:a",
                                                "urn:b",
                                                XMLConstants.XML_NS_URI,
                                                XMLConstants.XMLNS_ATTRIBUTE_NS_URI };
  /**
   * Names for created elements and attributes. Not "item", for which the DTD of the generated
   * documents declares default attributes: whether createElementNS attaches them is not specified
   * (only createElement must), and ph-xml-parser does, the JDK does not.
   */
  private static final String [] QNAMES = { "a",
                                            "p:a",
                                            "q:b",
                                            "xml:lang",
                                            "xmlns",
                                            "xmlns:p",
                                            "1bad",
                                            "p:",
                                            ":a",
                                            "a:b:c",
                                            "c",
                                            "b" };
  private static final String [] PREFIXES = { null, "", "p", "q", "xml", "xmlns", "m", "1bad" };
  private static final String [] TEXTS = { "", "x", "some text", "a<b&c", "  ", "\u00E4\uD800\uDC00" };

  /** One operation on one side: the document, the node pool and three random values */
  @FunctionalInterface
  private interface IOp
  {
    @Nullable
    Object apply (@NonNull Document aDoc, @NonNull List <Node> aPool, int nA, int nB, int nC) throws Exception;
  }

  @NonNull
  private static Node _node (@NonNull final List <Node> aPool, final int n)
  {
    return aPool.get (Math.floorMod (n, aPool.size ()));
  }

  @Nullable
  private static String _emptyToNull (@Nullable final String s)
  {
    return s == null || s.isEmpty () ? null : s;
  }

  @Nullable
  private static <T> T _pick (@NonNull final T [] aArray, final int n)
  {
    return aArray[Math.floorMod (n, aArray.length)];
  }

  @Nullable
  private static Node _child (@NonNull final Node aParent, final int n)
  {
    final NodeList aChildren = aParent.getChildNodes ();
    final int nLen = aChildren.getLength ();
    // one position past the end stands for null (append)
    final int nIndex = Math.floorMod (n, nLen + 1);
    return nIndex == nLen ? null : aChildren.item (nIndex);
  }

  private static final IOp APPEND_CHILD = (d, p, a, b, c) -> _node (p, b).appendChild (_node (p, a));
  private static final IOp INSERT_BEFORE = (d, p, a, b, c) -> _node (p, b).insertBefore (_node (p, a),
                                                                                         _child (_node (p, b), c));
  private static final IOp REPLACE_CHILD = (d, p, a, b, c) -> _node (p, b).replaceChild (_node (p, a),
                                                                                         _child (_node (p, b), c));
  private static final IOp CREATE_ELEMENT_NS = (d, p, a, b, c) -> {
    final Node ret = d.createElementNS (_pick (NAMESPACES, b), _pick (QNAMES, c));
    p.add (ret);
    return ret;
  };
  private static final IOp SUBSTRING_DATA = (d, p, a, b, c) -> ((CharacterData) _node (p, a)).substringData (b % 20 - 2,
                                                                                                             c % 20 -
                                                                                                                         2);
  private static final IOp IS_DEFAULT_NAMESPACE = (d, p, a, b, c) -> Boolean.valueOf (_node (p, a).isDefaultNamespace (
                                                                                                                       _pick (NAMESPACES,
                                                                                                                              b)));
  private static final IOp CLONE_NODE = (d, p, a, b, c) -> {
    final Node ret = _node (p, a).cloneNode ((c & 1) != 0);
    p.add (ret);
    return ret;
  };
  private static final IOp SPLIT_TEXT = (d, p, a, b, c) -> {
    final Node ret = ((Text) _node (p, a)).splitText (b % 20 - 2);
    p.add (ret);
    return ret;
  };
  private static final IOp COMPARE_POSITION = (d, p, a, b, c) -> {
    final short n = _node (p, a).compareDocumentPosition (_node (p, b));
    // disconnected: the other bits are implementation specific
    return Integer.valueOf ((n & Node.DOCUMENT_POSITION_DISCONNECTED) != 0 ? -1 : n);
  };
  private static final IOp REMOVE_ATTRIBUTE_NS = (d, p, a, b, c) -> {
    ((Element) _node (p, a)).removeAttributeNS (_pick (NAMESPACES, b), _pick (QNAMES, c));
    return null;
  };
  private static final IOp GET_ATTRIBUTE_NS = (d, p, a, b, c) -> ((Element) _node (p, a)).getAttributeNS (_pick (
                                                                                                                 NAMESPACES,
                                                                                                                 b),
                                                                                                          _pick (QNAMES,
                                                                                                                 c));
  private static final IOp GET_ELEMENTS_NS = (d, p, a, b, c) -> Integer.valueOf (((Element) _node (p, a))
                                                                                                         .getElementsByTagNameNS (_pick (NAMESPACES,
                                                                                                                                         b),
                                                                                                                                  (c &
                                                                                                                                   1) != 0 ? "*"
                                                                                                                                           : "a")
                                                                                                         .getLength ());
  private static final IOp ADOPT_NODE = (d, p, a, b, c) -> {
    final Node ret = d.adoptNode (_node (p, a));
    if (ret != null && !p.contains (ret))
      p.add (ret);
    return ret;
  };
  private static final IOp IMPORT_NODE = (d, p, a, b, c) -> {
    final Node ret = d.importNode (_node (p, a), (c & 1) != 0);
    p.add (ret);
    return ret;
  };
  private static final IOp REMOVE_ATTRIBUTE = (d, p, a, b, c) -> {
    ((Element) _node (p, a)).removeAttribute (_pick (QNAMES, b));
    return null;
  };
  private static final IOp ATTRIBUTE_NODE = (d, p, a, b, c) -> {
    final Element aElement = (Element) _node (p, a);
    final NamedNodeMap aAttrs = aElement.getAttributes ();
    if (aAttrs.getLength () == 0)
      return null;
    // the order of attributes is not defined: choose by name
    final List <String> aNames = new ArrayList <> ();
    for (int i = 0; i < aAttrs.getLength (); i++)
      aNames.add (aAttrs.item (i).getNodeName ());
    aNames.sort (null);
    final Attr aAttr = aElement.getAttributeNode (aNames.get (Math.floorMod (b, aNames.size ())));
    return (c & 1) != 0 ? aElement.removeAttributeNode (aAttr) : aAttr.getName ();
  };
  private static final IOp SET_ATTRIBUTE_NS = (d, p, a, b, c) -> {
    ((Element) _node (p, a)).setAttributeNS (_pick (NAMESPACES, b), _pick (QNAMES, c), "v");
    return null;
  };
  private static final IOp SET_PREFIX = (d, p, a, b, c) -> {
    _node (p, a).setPrefix (_pick (PREFIXES, b));
    return null;
  };

  private static final IOp [] OPS = {
                                      // structure
                                      APPEND_CHILD,
                                      INSERT_BEFORE,
                                      (d, p, a, b, c) -> _node (p, b).removeChild (_node (p, a)),
                                      REPLACE_CHILD,
                                      CLONE_NODE,
                                      IMPORT_NODE,
                                      CREATE_ELEMENT_NS,
                                      (d, p, a, b, c) -> {
                                        final Node ret = switch (Math.floorMod (b, 5))
                                        {
                                          case 0 -> d.createTextNode (_pick (TEXTS, c));
                                          case 1 -> d.createComment (_pick (TEXTS, c));
                                          case 2 -> d.createCDATASection (_pick (TEXTS, c));
                                          case 3 -> d.createProcessingInstruction (_pick (QNAMES, c), _pick (TEXTS, a));
                                          default -> d.createDocumentFragment ();
                                        };
                                        p.add (ret);
                                        return ret;
                                      },
                                      (d, p, a, b, c) -> {
                                        _node (p, a).normalize ();
                                        return null;
                                      },
                                      (d, p, a, b, c) -> {
                                        _node (p, a).setTextContent (_pick (TEXTS, b));
                                        return null;
                                      },
                                      (d, p, a, b, c) -> {
                                        _node (p, a).setNodeValue (_pick (TEXTS, b));
                                        return null;
                                      },
                                      // attributes
                                      (d, p, a, b, c) -> {
                                        ((Element) _node (p, a)).setAttribute (_pick (QNAMES, b), _pick (TEXTS, c));
                                        return null;
                                      },
                                      SET_ATTRIBUTE_NS,
                                      ATTRIBUTE_NODE,
                                      REMOVE_ATTRIBUTE,
                                      REMOVE_ATTRIBUTE_NS,
                                      GET_ATTRIBUTE_NS,
                                      (d, p, a, b, c) -> Boolean.valueOf (((Element) _node (p, a)).hasAttribute (_pick (
                                                                                                                        QNAMES,
                                                                                                                        b))),
                                      // character data
                                      (d, p, a, b, c) -> {
                                        ((CharacterData) _node (p, a)).appendData (_pick (TEXTS, b));
                                        return null;
                                      },
                                      (d, p, a, b, c) -> {
                                        ((CharacterData) _node (p, a)).deleteData (b % 20 - 2, c % 20 - 2);
                                        return null;
                                      },
                                      (d, p, a, b, c) -> {
                                        ((CharacterData) _node (p, a)).insertData (b % 20 - 2, _pick (TEXTS, c));
                                        return null;
                                      },
                                      (d, p, a, b, c) -> {
                                        ((CharacterData) _node (p, a)).replaceData (b % 20 - 2, c % 20 - 2, "r");
                                        return null;
                                      },
                                      SUBSTRING_DATA,
                                      SPLIT_TEXT,
                                      // namespaces, prefixes, names
                                      SET_PREFIX,
                                      (d, p, a, b, c) -> _node (p, a).lookupNamespaceURI (_pick (PREFIXES, b)),
                                      (d, p, a, b, c) -> {
                                        // "If more than one prefix are associated to the namespace
                                        // prefix, the returned namespace
                                        // prefix is implementation dependent": only whether one is
                                        // found, and that it is bound
                                        final Node aNode = _node (p, a);
                                        final String sNS = _pick (NAMESPACES, b);
                                        final String sPrefix = aNode.lookupPrefix (sNS);
                                        return sPrefix == null ? null
                                                               : "bound " +
                                                                 sNS.equals (aNode.lookupNamespaceURI (sPrefix));
                                      },
                                      IS_DEFAULT_NAMESPACE,
                                      // comparisons and queries
                                      COMPARE_POSITION,
                                      (d, p, a, b, c) -> Boolean.valueOf (_node (p, a).isEqualNode (_node (p, b))),
                                      (d, p, a, b, c) -> Boolean.valueOf (_node (p, a).isSameNode (_node (p, b))),
                                      (d, p, a, b, c) -> _node (p, a).getTextContent (),
                                      GET_ELEMENTS_NS,
                                      ADOPT_NODE };

  /**
   * Describes a result so that both sides can be compared: nodes by their position in the pool (or
   * their dump if they are new), everything else as text.
   */
  @NonNull
  private static String _describe (@Nullable final Object aResult, @NonNull final List <Node> aPool)
  {
    if (aResult instanceof final Node aNode)
    {
      for (int i = 0; i < aPool.size (); i++)
        if (aPool.get (i) == aNode)
          return "node#" + i;
      return "new " + aNode.getNodeType () + " " + aNode.getNodeName ();
    }
    return String.valueOf (aResult);
  }

  @NonNull
  private static String _apply (@NonNull final IOp aOp,
                                @NonNull final Document aDoc,
                                @NonNull final List <Node> aPool,
                                final int nA,
                                final int nB,
                                final int nC)
  {
    try
    {
      return _describe (aOp.apply (aDoc, aPool, nA, nB, nC), aPool);
    }
    catch (final DOMException ex)
    {
      return "DOMException " + ex.code;
    }
    catch (final ClassCastException ex)
    {
      // the operation does not apply to the chosen node
      return "n/a";
    }
    catch (final Exception ex)
    {
      // no operation declares a checked exception
      throw new IllegalStateException (ex);
    }
  }

  private static void _collectRecursive (@NonNull final Node aNode, @NonNull final List <Node> aTarget)
  {
    aTarget.add (aNode);
    for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      _collectRecursive (aChild, aTarget);
  }

  @NonNull
  private static String _dumpPool (@NonNull final List <Node> aPool)
  {
    final StringBuilder aSB = new StringBuilder ();
    for (final Node aNode : aPool)
      if (aNode.getParentNode () == null)
        aSB.append (DomPropertyTest.dump (aNode, false)).append ("--\n");
    return aSB.toString ();
  }

  /**
   * The operation to run on the JDK DOM instead, where the JDK deviates from DOM Level 3 Core
   * (listed in docs/jdk-differences.md): it does what the specification requires. Decided before
   * the operation.
   *
   * @return The operation for the JDK side
   */
  @NonNull
  private static IOp _getJdkOp (@NonNull final IOp aOp,
                                @NonNull final List <Node> aPool,
                                final int nA,
                                final int nB,
                                final int nC)
  {
    if (aOp == SET_PREFIX)
    {
      // NAMESPACE_ERR "if the specified prefix is malformed per the Namespaces in XML
      // specification": an element must not have the prefix xmlns, a name in the xmlns namespace
      // must have it (the rules of createElementNS/createAttributeNS). The JDK accepts both
      final Node aNode = _node (aPool, nA);
      final String sPrefix = _pick (PREFIXES, nB);
      if (sPrefix != null &&
          !sPrefix.isEmpty () &&
          aNode.getLocalName () != null &&
          aNode.getNamespaceURI () != null &&
          ((aNode.getNodeType () == Node.ELEMENT_NODE && "xmlns".equals (sPrefix)) ||
           (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals (aNode.getNamespaceURI ()) && !"xmlns".equals (sPrefix))))
        return (d, p, a, b, c) -> {
          // the other checks of the JDK come first (read-only, malformed names)
          final Node aClone = _node (p, a).cloneNode (false);
          aClone.setPrefix (_pick (PREFIXES, b));
          throw new DOMException (DOMException.NAMESPACE_ERR, "reserved prefix");
        };
      // Node.prefix: "When it is defined to be null, setting it has no effect, including if the
      // node is read-only" - for every node other than elements and attributes. The JDK raises
      // NAMESPACE_ERR
      final short nType = _node (aPool, nA).getNodeType ();
      if (nType != Node.ELEMENT_NODE && nType != Node.ATTRIBUTE_NODE)
        return (d, p, a, b, c) -> null;
    }
    if (aOp == APPEND_CHILD || aOp == INSERT_BEFORE)
    {
      // Node.appendChild/insertBefore: "If the newChild is already in the tree, it is first
      // removed"; HIERARCHY_REQUEST_ERR only for "a second DocumentType or Element node". The JDK
      // refuses to move the document element or document type within its document
      final Node aNew = _node (aPool, nA);
      final Node aParent = _node (aPool, nB);
      final short nType = aNew.getNodeType ();
      if (aNew == aParent)
      {
        // HIERARCHY_REQUEST_ERR "if the node to append is ... this node itself": the JDK accepts an
        // empty fragment appended to itself
        return (d, p, a, b, c) -> { throw new DOMException (DOMException.HIERARCHY_REQUEST_ERR, "itself"); };
      }
      if (nType == Node.DOCUMENT_FRAGMENT_NODE &&
          !aNew.hasChildNodes () &&
          aParent.getNodeType () == Node.DOCUMENT_TYPE_NODE)
      {
        // NO_MODIFICATION_ALLOWED_ERR "if this node is readonly": the JDK accepts an empty
        // fragment for a document type
        return (d, p, a, b, c) -> { throw new DOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, "read-only"); };
      }
      if (aParent.getNodeType () == Node.DOCUMENT_NODE &&
          aNew.getParentNode () == aParent &&
          (nType == Node.ELEMENT_NODE || nType == Node.DOCUMENT_TYPE_NODE))
        return (d, p, a, b, c) -> {
          final Node aRef = aOp == APPEND_CHILD ? null : _child (aParent, c);
          aParent.removeChild (aNew);
          return aParent.insertBefore (aNew, aRef);
        };
    }
    if ((aOp == REMOVE_ATTRIBUTE_NS || aOp == GET_ATTRIBUTE_NS || aOp == GET_ELEMENTS_NS) &&
        "".equals (_pick (NAMESPACES, nB)))
    {
      // section 1.3.3: "empty strings, when given as a namespace URI, are converted to null"; the
      // JDK compares the empty string literally. Index 0 of NAMESPACES is null
      return (d, p, a, b, c) -> aOp.apply (d, p, a, 0, c);
    }
    if (aOp == SUBSTRING_DATA && _node (aPool, nA) instanceof final CharacterData aData)
    {
      // INDEX_SIZE_ERR "if the specified offset is negative or greater than the number of 16-bit
      // units in data": the JDK also refuses an offset equal to the length
      if (nB % 20 - 2 == aData.getLength () && nC % 20 - 2 >= 0)
        return (d, p, a, b, c) -> "";
    }
    if (aOp == SPLIT_TEXT && _node (aPool, nA) instanceof final CDATASection aCData)
    {
      // Text.splitText: "A new node of the same type ... is returned"; the JDK returns a Text node
      // for a CDATA section
      return (d, p, a, b, c) -> {
        final int nOffset = b % 20 - 2;
        final String sData = aCData.getData ();
        if (nOffset < 0 || nOffset > sData.length ())
          throw new DOMException (DOMException.INDEX_SIZE_ERR, "offset");
        final Node ret = d.createCDATASection (sData.substring (nOffset));
        aCData.setData (sData.substring (0, nOffset));
        if (aCData.getParentNode () != null)
          aCData.getParentNode ().insertBefore (ret, aCData.getNextSibling ());
        p.add (ret);
        return ret;
      };
    }
    if (aOp == COMPARE_POSITION && _getRoot (_node (aPool, nA)) != _getRoot (_node (aPool, nB)))
    {
      // nodes of different trees are disconnected; the JDK still sees a document type removed from
      // its document as contained in it
      return (d, p, a, b, c) -> Integer.valueOf (-1);
    }
    if (aOp == IS_DEFAULT_NAMESPACE)
    {
      // section 1.3.3: the empty namespace URI is null; the JDK compares it literally
      return (d, p, a, b, c) -> Boolean.valueOf (_node (p, a).isDefaultNamespace (_emptyToNull (_pick (NAMESPACES,
                                                                                                       b))));
    }
    if (aOp == CREATE_ELEMENT_NS)
    {
      // section 1.3.3: "empty strings, when given as a namespace URI, are converted to null"; the
      // JDK accepts a prefix with the empty namespace URI
      return (d, p, a, b, c) -> {
        final Node ret = d.createElementNS (_emptyToNull (_pick (NAMESPACES, b)), _pick (QNAMES, c));
        p.add (ret);
        return ret;
      };
    }
    if (aOp == SET_ATTRIBUTE_NS)
    {
      // Element.setAttributeNS raises INVALID_CHARACTER_ERR and NAMESPACE_ERR as
      // Document.createAttributeNS does; the JDK skips these checks when an attribute with the same
      // namespace URI and local name exists
      return (d, p, a, b, c) -> {
        final Element aElement = (Element) _node (p, a);
        final String sNS = _emptyToNull (_pick (NAMESPACES, b));
        d.createAttributeNS (sNS, _pick (QNAMES, c));
        aElement.setAttributeNS (sNS, _pick (QNAMES, c), "v");
        return null;
      };
    }
    if (aOp == REPLACE_CHILD)
    {
      final Node aParent0 = _node (aPool, nB);
      final Node aNew0 = _node (aPool, nA);
      final Node aOld0 = _child (aParent0, nC);
      if (aNew0 == aParent0)
      {
        // HIERARCHY_REQUEST_ERR "if the node to put in is one of this node's ancestors or this node
        // itself": the JDK loops forever for a document fragment
        return (d, p, a, b, c) -> { throw new DOMException (DOMException.HIERARCHY_REQUEST_ERR, "itself"); };
      }

      // NOT_FOUND_ERR: "oldChild is not a child of this node"; the JDK throws a
      // NullPointerException for null
      if (aOld0 == null)
        return (d, p, a, b, c) -> { throw new DOMException (DOMException.NOT_FOUND_ERR, "null is no child"); };

      // as above: the node to insert is first removed, so it is no second document type or element
      final short nType = aNew0.getNodeType ();
      if (aParent0.getNodeType () == Node.DOCUMENT_NODE &&
          aNew0.getParentNode () == aParent0 &&
          aOld0 != aNew0 &&
          (nType == Node.ELEMENT_NODE || nType == Node.DOCUMENT_TYPE_NODE))
        return (d, p, a, b, c) -> {
          aParent0.removeChild (aNew0);
          aParent0.insertBefore (aNew0, aOld0);
          return aParent0.removeChild (aOld0);
        };

      // The JDK throws a ClassCastException when the document type or document element of a
      // document is replaced by a node of another type
      final Node aParent = _node (aPool, nB);
      final Node aNew = _node (aPool, nA);
      final Node aOld = _child (aParent, nC);
      if (aParent.getNodeType () == Node.DOCUMENT_NODE &&
          aOld != null &&
          aOld != aNew &&
          (aOld.getNodeType () == Node.DOCUMENT_TYPE_NODE || aOld.getNodeType () == Node.ELEMENT_NODE) &&
          aNew.getNodeType () != aOld.getNodeType ())
        return (d, p, a, b, c) -> {
          aParent.insertBefore (aNew, aOld);
          return aParent.removeChild (aOld);
        };
    }
    return aOp;
  }

  /**
   * @return <code>true</code> if the node is or contains an element with a defaulted (not
   *         specified) attribute
   */
  private static boolean _hasDefaultedAttributeRecursive (@NonNull final Node aNode)
  {
    if (aNode instanceof final Element aElement)
    {
      final NamedNodeMap aAttrs = aElement.getAttributes ();
      for (int i = 0; i < aAttrs.getLength (); i++)
        if (!((Attr) aAttrs.item (i)).getSpecified ())
          return true;
    }
    for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (_hasDefaultedAttributeRecursive (aChild))
        return true;
    return false;
  }

  @NonNull
  private static Node _getRoot (@NonNull final Node aNode)
  {
    Node ret = aNode.getNodeType () == Node.ATTRIBUTE_NODE && ((Attr) aNode).getOwnerElement () != null ? ((Attr) aNode)
                                                                                                                        .getOwnerElement ()
                                                                                                        : aNode;
    while (ret.getParentNode () != null)
      ret = ret.getParentNode ();
    return ret;
  }

  /**
   * @return <code>true</code> if the default namespace declaration that B.3 finds for the node is
   *         <code>xmlns=""</code>
   */
  private static boolean _isDefaultUndeclared (@NonNull final Node aNode)
  {
    Node aElement = aNode.getNodeType () == Node.ATTRIBUTE_NODE ? ((Attr) aNode).getOwnerElement () : aNode;
    if (aElement != null && aElement.getNodeType () == Node.DOCUMENT_NODE)
      aElement = ((Document) aElement).getDocumentElement ();
    while (aElement != null && aElement.getNodeType () != Node.ELEMENT_NODE)
      aElement = aElement.getParentNode ();
    while (aElement != null && aElement.getNodeType () == Node.ELEMENT_NODE)
    {
      if (aElement.getPrefix () == null)
        return false;
      final Attr aDecl = ((Element) aElement).getAttributeNodeNS (XMLConstants.XMLNS_ATTRIBUTE_NS_URI, "xmlns");
      if (aDecl != null)
        return aDecl.getValue ().isEmpty ();
      aElement = aElement.getParentNode ();
    }
    return false;
  }

  /**
   * @return <code>true</code> if the specification leaves the result of the operation to the
   *         implementation, so it is applied to neither side
   */
  private static boolean _isImplementationDependent (@NonNull final IOp aOp,
                                                     @NonNull final List <Node> aPool,
                                                     final int nA,
                                                     final int nB,
                                                     final int nC)
  {
    // Node.insertBefore: "Inserting a node before itself is implementation dependent";
    // Node.replaceChild: "Replacing a node with itself is implementation dependent"
    if ((aOp == INSERT_BEFORE || aOp == REPLACE_CHILD) && _node (aPool, nA) == _child (_node (aPool, nB), nC))
      return true;
    // Node.isDefaultNamespace where the default namespace in scope is undeclared by xmlns="": the
    // algorithm of B.3 compares the empty value with the argument literally (the JDK), while B.4
    // and section 1.3.3 treat an empty namespace URI as null (ph-xml-parser). Not compared
    if (aOp == IS_DEFAULT_NAMESPACE && _isDefaultUndeclared (_node (aPool, nA)))
      return true;
    // Section 1.3.3: namespace aware methods identify attributes by namespace URI and local name,
    // DOM Level 1 attributes have neither, and "mixing both sets of methods can lead to
    // unpredictable results"
    if ((aOp == REMOVE_ATTRIBUTE_NS || aOp == GET_ATTRIBUTE_NS || aOp == SET_ATTRIBUTE_NS) &&
        _node (aPool, nA) instanceof final Element aElement)
    {
      final NamedNodeMap aAttrs = aElement.getAttributes ();
      for (int i = 0; i < aAttrs.getLength (); i++)
        if (aAttrs.item (i).getLocalName () == null)
          return true;
    }
    // Document.adoptNode/importNode: "Default attributes are discarded, though if the document
    // being adopted into defines default attributes for this element name, those are assigned" -
    // the JDK DOM does not know the DTD defaults after parsing and drops them
    if ((aOp == ADOPT_NODE || aOp == IMPORT_NODE) && _hasDefaultedAttributeRecursive (_node (aPool, nA)))
      return true;
    // Element.removeAttribute*: "If the removed attribute is known to have a default value, an
    // attribute immediately appears" - whether defaults are still known once the DocumentType is
    // removed from the document is not defined (the JDK forgets them, ph-xml-parser keeps them)
    if ((aOp == REMOVE_ATTRIBUTE || aOp == REMOVE_ATTRIBUTE_NS || aOp == ATTRIBUTE_NODE) &&
        _node (aPool, nA).getOwnerDocument () != null &&
        _node (aPool, nA).getOwnerDocument ().getDoctype () == null)
      return true;
    // Node.prefix: "setting it to an empty string is implementation dependent"
    if (aOp == SET_PREFIX && "".equals (_pick (PREFIXES, nB)))
      return true;
    if (aOp == CLONE_NODE)
    {
      // Node.cloneNode: "Cloning Document, DocumentType, Entity, and Notation nodes is
      // implementation dependent"
      final short nType = _node (aPool, nA).getNodeType ();
      return nType == Node.DOCUMENT_NODE ||
             nType == Node.DOCUMENT_TYPE_NODE ||
             nType == Node.ENTITY_NODE ||
             nType == Node.NOTATION_NODE;
    }
    return false;
  }

  /**
   * Two exception codes of which the specification allows either, because both conditions hold and
   * the order of the checks is not defined.
   */
  private static final String [] [] EITHER_CODE = {
                                                    // a read-only parent (DocumentType, Entity)
                                                    // that
                                                    // also does not allow the child's type
                                                    { "DOMException 7", "DOMException 3" },
                                                    // a read-only parent of which the node is no
                                                    // child
                                                    { "DOMException 7", "DOMException 8" },
                                                    // a child that is not allowed and a reference
                                                    // child that is none
                                                    { "DOMException 3", "DOMException 8" },
                                                    // a child that is not allowed and comes from
                                                    // another document
                                                    { "DOMException 3", "DOMException 4" } };

  private static boolean _isEitherCode (@NonNull final String sExpected, @NonNull final String sActual)
  {
    for (final String [] aPair : EITHER_CODE)
      if ((aPair[0].equals (sExpected) && aPair[1].equals (sActual)) ||
          (aPair[1].equals (sExpected) && aPair[0].equals (sActual)))
        return true;
    return false;
  }

  private static void _check (@NonNull final String sXml, @NonNull final List <Integer> aOps) throws Exception
  {
    final DocumentBuilderFactory aJdkF = DocumentBuilderFactory.newDefaultInstance ();
    aJdkF.setNamespaceAware (true);
    final DocumentBuilderFactory aOwnF = new PhXmlDocumentBuilderFactory (EParserFlavour.FAST);
    aOwnF.setNamespaceAware (true);
    final Document aJdk = aJdkF.newDocumentBuilder ().parse (new InputSource (new NonBlockingStringReader (sXml)));
    final Document aOwn = aOwnF.newDocumentBuilder ().parse (new InputSource (new NonBlockingStringReader (sXml)));
    final List <Node> aJdkPool = new ArrayList <> ();
    final List <Node> aOwnPool = new ArrayList <> ();
    _collectRecursive (aJdk, aJdkPool);
    _collectRecursive (aOwn, aOwnPool);
    assertEquals (aJdkPool.size (), aOwnPool.size ());

    final StringBuilder aLog = new StringBuilder (sXml);
    for (int i = 0; i + 3 < aOps.size (); i += 4)
    {
      final IOp aOp = OPS[Math.floorMod (aOps.get (i).intValue (), OPS.length)];
      final int nA = aOps.get (i + 1).intValue ();
      final int nB = aOps.get (i + 2).intValue ();
      final int nC = aOps.get (i + 3).intValue ();
      if (_isImplementationDependent (aOp, aOwnPool, nA, nB, nC))
        continue;
      final String sJdk = _apply (_getJdkOp (aOp, aJdkPool, nA, nB, nC), aJdk, aJdkPool, nA, nB, nC);
      final String sOwn = _apply (aOp, aOwn, aOwnPool, nA, nB, nC);
      aLog.append ("\nop ")
          .append (Math.floorMod (aOps.get (i).intValue (), OPS.length))
          .append (' ')
          .append (nA)
          .append (' ')
          .append (nB)
          .append (' ')
          .append (nC)
          .append (" [")
          .append (_node (aJdkPool, nA).getNodeName ())
          .append (", ")
          .append (_node (aJdkPool, nB).getNodeName ())
          .append ("] -> ")
          .append (sJdk);
      if (!_isEitherCode (sJdk, sOwn))
      {
        Node aTop = _node (aJdkPool, nA);
        while (aTop.getParentNode () != null)
          aTop = aTop.getParentNode ();
        assertEquals (aLog.toString () + "\nTree of the first node:\n" + DomPropertyTest.dump (aTop, false),
                      sJdk,
                      sOwn);
      }
      assertEquals (aLog.toString (), _dumpPool (aJdkPool), _dumpPool (aOwnPool));
    }
  }

  @Test
  public void testOperationsLikeJdk ()
  {
    final IGenerator <String> aDocs = new RandomXmlGenerator (true, true, 3).setParameterEntities (false);
    new PropertyChecker ().forAll (aDocs,
                                   Generators.lists (Generators.ints (0, 199), 4, 80),
                                   FastDomMutationPropertyTest::_check);
  }
}
