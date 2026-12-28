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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import javax.xml.parsers.DocumentBuilderFactory;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.dom.DomAlgorithms;
import com.helger.xmlparser.dom.PhXmlDocumentBuilderFactory;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Properties of the compact DOM's array layout, checked against the fast DOM (an independent object
 * tree) for randomly indented documents: indentation white space that is stored inline (newlines
 * followed by only spaces or only tabs) and white space that is not (mixed, leading spaces, CR LF),
 * parents found without a known parent (nodes reached through <code>getElementsByTagName</code>),
 * sibling links, attribute counts (last attribute flag), processing instruction data (side table)
 * and the text content.
 *
 * @author Philip Helger
 */
public final class CompactLayoutPropertyTest
{
  private static final String [] WHITESPACE = { "",
                                                "\n",
                                                "\n  ",
                                                "\n    ",
                                                "\n\n\t",
                                                "\t\t",
                                                "   ",
                                                " \n ",
                                                "\t \n",
                                                "\r\n  ",
                                                "\n \t",
                                                "\n" + " ".repeat (40) };
  private static final String [] NAMES = { "a", "b", "item", "p:x" };
  private static final String [] WORDS = { "w", "two words", " lead", "trail ", "été", "€", "a&amp;b" };

  private static final IGenerator <String> DOCS = CompactLayoutPropertyTest::_generate;

  private static <T> T _pick (@NonNull final ChoiceSequence aCS, final T @NonNull [] aArray)
  {
    return aArray[(int) aCS.draw (aArray.length - 1)];
  }

  private static void _appendElementRecursive (@NonNull final ChoiceSequence aCS, @NonNull final StringBuilder aSB, final int nDepth)
  {
    final String sName = _pick (aCS, NAMES);
    aSB.append ('<').append (sName);
    final int nAttrs = (int) aCS.draw (3);
    for (int i = 0; i < nAttrs; i++)
      aSB.append (" at").append (i).append ("='").append (_pick (aCS, WORDS)).append (_pick (aCS, WHITESPACE)).append ('\'');
    final int nChildren = nDepth >= 4 ? 0 : (int) aCS.draw (5);
    if (nChildren == 0 && aCS.draw (1) == 0)
    {
      aSB.append ("/>");
      return;
    }
    aSB.append ('>');
    for (int i = 0; i < nChildren; i++)
    {
      aSB.append (_pick (aCS, WHITESPACE));
      switch ((int) aCS.draw (5))
      {
        case 0:
        case 1:
          _appendElementRecursive (aCS, aSB, nDepth + 1);
          break;
        case 2:
          aSB.append (_pick (aCS, WORDS));
          break;
        case 3:
          aSB.append ("<!--").append (_pick (aCS, WHITESPACE)).append ("c-->");
          break;
        case 4:
          aSB.append ("<?pi").append (aCS.draw (1) == 0 ? "" : " " + _pick (aCS, WORDS)).append ("?>");
          break;
        default:
          aSB.append ("<![CDATA[").append (_pick (aCS, WHITESPACE)).append ("]]>");
          break;
      }
    }
    aSB.append (_pick (aCS, WHITESPACE)).append ("</").append (sName).append ('>');
  }

  @NonNull
  private static String _generate (@NonNull final ChoiceSequence aCS)
  {
    final StringBuilder aSB = new StringBuilder ();
    if (aCS.draw (1) == 0)
      aSB.append ("<?top data?>").append (_pick (aCS, WHITESPACE));
    aSB.append ("<root xmlns:p='urn:p'>");
    _appendElementRecursive (aCS, aSB, 0);
    aSB.append (_pick (aCS, WHITESPACE)).append ("</root>");
    return aSB.toString ();
  }

  @NonNull
  private static Document _parse (@NonNull final String sXml, @NonNull final EParserFlavour eFlavour, final boolean bCoalescing)
                                                                                                                                     throws Exception
  {
    final DocumentBuilderFactory aDBF = new PhXmlDocumentBuilderFactory (eFlavour);
    aDBF.setNamespaceAware (true);
    aDBF.setCoalescing (bCoalescing);
    return aDBF.newDocumentBuilder ().parse (new InputSource (new NonBlockingStringReader (sXml)));
  }

  /**
   * The node reached through the child list of its parent: the same object, with the same
   * siblings.
   */
  private static void _checkNavigation (@NonNull final Node aNode)
  {
    final Node aParent = aNode.getParentNode ();
    assertNotNull (aParent);
    final NodeList aChildren = aParent.getChildNodes ();
    boolean bFound = false;
    for (int i = 0; i < aChildren.getLength (); i++)
      if (aChildren.item (i) == aNode)
      {
        bFound = true;
        assertSame (i == 0 ? null : aChildren.item (i - 1), aNode.getPreviousSibling ());
        assertSame (i == aChildren.getLength () - 1 ? null : aChildren.item (i + 1), aNode.getNextSibling ());
      }
    assertTrue (bFound);
    if (aNode.getPreviousSibling () == null)
      assertSame (aNode, aParent.getFirstChild ());
    if (aNode.getNextSibling () == null)
      assertSame (aNode, aParent.getLastChild ());
  }

  private static void _check (@NonNull final String sXml, final boolean bCoalescing) throws Exception
  {
    final Document aFast = _parse (sXml, EParserFlavour.FAST, bCoalescing);
    final Document aCompact = _parse (sXml, EParserFlavour.COMPACT, bCoalescing);
    assertTrue (aCompact instanceof CompactDocument);
    // structure, names, values, attributes, PIs
    assertTrue (sXml, DomAlgorithms.isEqualNode (aFast, aCompact));
    assertTrue (sXml, aCompact.isEqualNode (aFast));
    assertEquals (sXml, aFast.getDocumentElement ().getTextContent (), aCompact.getDocumentElement ().getTextContent ());

    // elements reached without their parent being known
    final NodeList aFastElements = aFast.getElementsByTagName ("*");
    final NodeList aCompactElements = aCompact.getElementsByTagName ("*");
    assertEquals (aFastElements.getLength (), aCompactElements.getLength ());
    for (int i = 0; i < aCompactElements.getLength (); i++)
    {
      final Node aElement = aCompactElements.item (i);
      final Node aFastElement = aFastElements.item (i);
      assertEquals (sXml, aFastElement.getAttributes ().getLength (), aElement.getAttributes ().getLength ());
      assertEquals (sXml, aFastElement.getParentNode ().getNodeName (), aElement.getParentNode ().getNodeName ());
      if (aElement != aCompact.getDocumentElement ())
        _checkNavigation (aElement);
      // the children (text, comments, PIs) of each element
      for (Node aChild = aElement.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      {
        assertSame (aElement, aChild.getParentNode ());
        if (aChild.getNodeType () != Node.ELEMENT_NODE)
          assertEquals (aChild.getNodeValue ().length (), aChild.getTextContent ().length ());
      }
    }
    assertNull (aCompact.getParentNode ());
    assertNull (aCompact.getDocumentElement ().getNextSibling ());
  }

  @Test
  public void testLikeFastDom ()
  {
    new PropertyChecker ().forAll (DOCS, sXml -> _check (sXml, false));
  }

  @Test
  public void testLikeFastDomCoalescing ()
  {
    new PropertyChecker ().forAll (DOCS, sXml -> _check (sXml, true));
  }
}
