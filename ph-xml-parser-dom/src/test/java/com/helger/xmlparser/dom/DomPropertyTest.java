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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import javax.xml.parsers.DocumentBuilderFactory;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.dom.compact.CompactDocument;
import com.helger.xmlparser.dom.fast.FastDocument;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.sax.RandomXmlGenerator;

/**
 * Both DOM flavours (fast and compact) against the JDK DOM for random documents, with different
 * builder options.
 *
 * @author Philip Helger
 */
public final class DomPropertyTest
{
  private static final IGenerator <String> DOCS = new RandomXmlGenerator (true, true, 4);

  private static void _dumpNode (@NonNull final Node aNode, @NonNull final StringBuilder aSB)
  {
    aSB.append (aNode.getNodeType ()).append (' ').append (aNode.getNodeName ());
    aSB.append (" {")
       .append (aNode.getNamespaceURI ())
       .append ('}')
       .append (aNode.getLocalName ())
       .append ('|')
       .append (aNode.getPrefix ());
    final String sValue = aNode.getNodeValue ();
    if (sValue != null)
      aSB.append (" = ").append (sValue.replace ("\n", "\\n").replace ("\r", "\\r"));
    if (aNode instanceof final Element aElement)
    {
      final NamedNodeMap aAttrs = aElement.getAttributes ();
      final TreeMap <String, String> aSorted = new TreeMap <> ();
      for (int i = 0; i < aAttrs.getLength (); i++)
      {
        final Attr aAttr = (Attr) aAttrs.item (i);
        aSorted.put (aAttr.getName () + " " + aAttr.getNamespaceURI (),
                     "{" +
                                       aAttr.getNamespaceURI () +
                                       "}" +
                                       aAttr.getLocalName () +
                                       "=" +
                                       aAttr.getValue () +
                                       (aAttr.getSpecified () ? "" : " (default)"));
        assertSame (aElement, aAttr.getOwnerElement ());
        // several attributes may have the same qualified name in different namespaces (DOM
        // mutations): then getAttribute may give any of them
        int nSameName = 0;
        for (int j = 0; j < aAttrs.getLength (); j++)
          if (aAttrs.item (j).getNodeName ().equals (aAttr.getName ()))
            nSameName++;
        if (nSameName == 1)
          assertEquals (aAttr.getValue (), aElement.getAttribute (aAttr.getName ()));
      }
      aSB.append (' ').append (aSorted);
      aSB.append (" text=").append (aElement.getTextContent ().length ());
    }
    if (aNode instanceof final DocumentType aDT)
      aSB.append (" ")
         .append (aDT.getPublicId ())
         .append (' ')
         .append (aDT.getSystemId ())
         .append (" entities=")
         .append (aDT.getEntities ().getLength ());
    aSB.append ('\n');
  }

  /**
   * Collects the children for the dump. With flattening, entity references are replaced by their
   * children and adjacent text nodes are merged (the form of a tree with expanded entities).
   */
  private static void _collectChildren (@NonNull final Node aParent,
                                        @NonNull final List <Node> aTarget,
                                        final boolean bFlatten)
  {
    final NodeList aChildren = aParent.getChildNodes ();
    for (int i = 0; i < aChildren.getLength (); i++)
    {
      final Node aChild = aChildren.item (i);
      // the navigation API must be consistent
      assertSame (aParent, aChild.getParentNode ());
      assertSame (aChild, i == 0 ? aParent.getFirstChild () : aChildren.item (i - 1).getNextSibling ());
      if (i > 0)
        assertSame (aChildren.item (i - 1), aChild.getPreviousSibling ());
      if (bFlatten && aChild.getNodeType () == Node.ENTITY_REFERENCE_NODE)
        _collectChildren (aChild, aTarget, true);
      else
        aTarget.add (aChild);
    }
  }

  private static void _dumpRecursive (@NonNull final Node aNode,
                                      @NonNull final StringBuilder aSB,
                                      final boolean bFlatten)
  {
    _dumpNode (aNode, aSB);
    final List <Node> aChildren = new ArrayList <> ();
    _collectChildren (aNode, aChildren, bFlatten);
    int i = 0;
    while (i < aChildren.size ())
    {
      final Node aChild = aChildren.get (i);
      if (bFlatten && aChild.getNodeType () == Node.TEXT_NODE)
      {
        final StringBuilder aText = new StringBuilder ();
        while (i < aChildren.size () && aChildren.get (i).getNodeType () == Node.TEXT_NODE)
          aText.append (aChildren.get (i++).getNodeValue ());
        aSB.append ("3 #text {null}null|null = ")
           .append (aText.toString ().replace ("\n", "\\n").replace ("\r", "\\r"))
           .append ('\n');
        continue;
      }
      _dumpRecursive (aChild, aSB, bFlatten);
      i++;
    }
  }

  @NonNull
  public static String dump (@NonNull final Node aRoot, final boolean bFlatten)
  {
    final StringBuilder aSB = new StringBuilder ();
    _dumpRecursive (aRoot, aSB, bFlatten);
    return aSB.toString ();
  }

  private static void _check (@NonNull final String sXml,
                              @NonNull final EParserFlavour eFlavour,
                              final boolean bNamespaces,
                              final boolean bCoalescing,
                              final boolean bExpand,
                              final boolean bIgnoreComments) throws Exception
  {
    final DocumentBuilderFactory aJdkF = DocumentBuilderFactory.newDefaultInstance ();
    final DocumentBuilderFactory aOwnF = new PhXmlDocumentBuilderFactory (eFlavour);
    for (final DocumentBuilderFactory aF : new DocumentBuilderFactory [] { aJdkF, aOwnF })
    {
      aF.setNamespaceAware (bNamespaces);
      aF.setCoalescing (bCoalescing);
      aF.setExpandEntityReferences (bExpand);
      aF.setIgnoringComments (bIgnoreComments);
    }
    // The JDK DOM leaves entity reference nodes empty (and loses their content): compare a
    // tree with entity references against the JDK tree with expanded entities
    aJdkF.setExpandEntityReferences (true);
    final Document aJdk = aJdkF.newDocumentBuilder ().parse (new InputSource (new NonBlockingStringReader (sXml)));
    final Document aOwn = aOwnF.newDocumentBuilder ().parse (new InputSource (new NonBlockingStringReader (sXml)));
    assertTrue (eFlavour == EParserFlavour.COMPACT ? aOwn instanceof CompactDocument : aOwn instanceof FastDocument);
    assertEquals (eFlavour + "\n" + sXml, dump (aJdk, false), dump (aOwn, !bExpand));
    if (bExpand)
    {
      assertTrue (sXml, DomAlgorithms.isEqualNode (aJdk.getDocumentElement (), aOwn.getDocumentElement ()));
      assertTrue (sXml, aOwn.getDocumentElement ().isEqualNode (aJdk.getDocumentElement ()));
    }
    assertEquals (aJdk.getElementsByTagName ("*").getLength (), aOwn.getElementsByTagName ("*").getLength ());
    assertEquals (aJdk.getElementsByTagNameNS ("*", "*").getLength (),
                  aOwn.getElementsByTagNameNS ("*", "*").getLength ());
    assertTrue (aJdk.getXmlStandalone () == aOwn.getXmlStandalone ());
  }

  private static void _check (@NonNull final String sXml,
                              final boolean bNamespaces,
                              final boolean bCoalescing,
                              final boolean bExpand,
                              final boolean bIgnoreComments) throws Exception
  {
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
      _check (sXml, eFlavour, bNamespaces, bCoalescing, bExpand, bIgnoreComments);
  }

  @Test
  public void testDefaultOptions ()
  {
    new PropertyChecker ().forAll (DOCS, sXml -> _check (sXml, true, false, true, false));
  }

  @Test
  public void testCoalescingWithoutComments ()
  {
    new PropertyChecker ().forAll (DOCS, sXml -> _check (sXml, true, true, true, true));
  }

  @Test
  public void testEntityReferences ()
  {
    new PropertyChecker ().forAll (DOCS, sXml -> _check (sXml, true, false, false, false));
  }

  @Test
  public void testNotNamespaceAware ()
  {
    new PropertyChecker ().forAll (new RandomXmlGenerator (false, true, 4),
                                   sXml -> _check (sXml, false, false, true, false));
  }
}
