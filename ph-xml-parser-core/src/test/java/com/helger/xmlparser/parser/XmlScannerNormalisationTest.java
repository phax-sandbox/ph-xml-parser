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

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

/**
 * Line end normalisation (XML 1.0 section 2.11) and attribute value normalisation (section 3.3.3) by
 * {@link XmlScanner}.
 *
 * @author Philip Helger
 */
public final class XmlScannerNormalisationTest
{
  private static final XmlParserSettings [] SETTINGS = { new XmlParserSettings (),
                                                         new XmlParserSettings ().setCharBufferSize (1),
                                                         new XmlParserSettings ().setCharBufferSize (2),
                                                         new XmlParserSettings ().setCharBufferSize (5),
                                                         new XmlParserSettings ().setFlavour (EParserFlavour.COMPACT) };

  /**
   * Checks the merged token sequence of a document with all settings (also with tiny buffers).
   */
  private static void _assertTokens (@NonNull final String sXml, @NonNull final String... aExpected) throws Exception
  {
    final List <String> aExpectedList = Arrays.asList (aExpected);
    for (final XmlParserSettings aSettings : SETTINGS)
      assertEquals ("Buffer size " + aSettings.getCharBufferSize (),
                    aExpectedList,
                    ScannerTestHelper.merge (ScannerTestHelper.tokens (aSettings, sXml)));
  }

  @NonNull
  private static String _attrValue (@NonNull final String sXml, final int nAttr) throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source (sXml));
    while (true)
    {
      final int nToken = aScanner.next ();
      if (nToken == XmlScanner.START_ELEMENT)
        return aScanner.getAttributeValue (nAttr);
      if (nToken == XmlScanner.END_DOCUMENT)
        throw new IllegalStateException ("No element");
    }
  }

  @Test
  public void testLineEndsInContent () throws Exception
  {
    // CR LF and a single CR become LF
    _assertTokens ("<a>x\ry\r\nz\n\r\nw\r\r</a>", "<a>", "T[x\ny\nz\n\nw\n\n]", "</a>", "EOD");
  }

  @Test
  public void testNelAndLineSeparatorAreNoLineEnds () throws Exception
  {
    // XML 1.0 does not treat NEL (#x85) and LS (#x2028) as line ends (only XML 1.1 does)
    _assertTokens ("<a>x\u0085y z\r\u0085</a>", "<a>", "T[x\u0085y z\n\u0085]", "</a>", "EOD");
    // nor in a document labelled 1.1 when XML 1.1 support is off
    for (final XmlParserSettings aSettings : SETTINGS)
      assertEquals (Arrays.asList ("<a>", "T[x\u0085y\n\u0085]", "</a>", "EOD"),
                    ScannerTestHelper.merge (ScannerTestHelper.tokens (aSettings.clone ().setXml11Enabled (false),
                                                                       "<?xml version='1.1'?><a>x\u0085y\r\u0085</a>")));

    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source ("<a>\u0085 <b/></a>"));
    aScanner.next ();
    aScanner.next ();
    aScanner.next ();
    assertEquals ("b", aScanner.getElementName ().getQName ());
    assertEquals (1, aScanner.getLineNumber ());
  }

  @Test
  public void testLineEndsInCDataCommentAndPI () throws Exception
  {
    _assertTokens ("<a><![CDATA[x\r\ny\rz\n]]></a>", "<a>", "T[x\ny\nz\n]", "</a>", "EOD");
    _assertTokens ("<a><!--x\r\ny\rz--></a>", "<a>", "C[x\ny\nz]", "</a>", "EOD");
    _assertTokens ("<?pi x\r\ny\rz?><a/>", "PI[pi|x\ny\nz]", "<a>", "</a>", "EOD");
    // between PI target and data
    _assertTokens ("<?pi\r\nx?><a/>", "PI[pi|x]", "<a>", "</a>", "EOD");
  }

  @Test
  public void testLineEndsInEntities () throws Exception
  {
    // a CR LF in an entity value is normalised when the document is read
    _assertTokens ("<!DOCTYPE a [<!ENTITY e 'x\r\ny'>]><a>&e;</a>", "DOCTYPE", "<a>", "T[x\ny]", "</a>", "EOD");
    // a character reference to CR in an entity value puts a CR into the replacement text, which is
    // not normalised any more
    _assertTokens ("<!DOCTYPE a [<!ENTITY e 'x&#13;y&#13;&#10;z'>]><a>&e;</a>",
                   "DOCTYPE",
                   "<a>",
                   "T[x\ry\r\nz]",
                   "</a>",
                   "EOD");
    // a character reference to CR in content is not normalised either
    _assertTokens ("<a>x&#13;&#10;y&#xD;</a>", "<a>", "T[x\r\ny\r]", "</a>", "EOD");
    // the same in a comment in the replacement text
    _assertTokens ("<!DOCTYPE a [<!ENTITY e '<!--x&#13;y-->'>]><a>&e;</a>", "DOCTYPE", "<a>", "C[x\ry]", "</a>", "EOD");
  }

  @Test
  public void testAttributeValueWhiteSpace () throws Exception
  {
    // each line end (after line end normalisation) and each tab becomes a space; nothing is collapsed
    _assertTokens ("<a x='1\r\n2\r3\n4\t5  6 '/>", "<a x=\"1 2 3 4 5  6 \">", "</a>", "EOD");
    _assertTokens ("<a x=\"\r\n\r\n\"/>", "<a x=\"  \">", "</a>", "EOD");
  }

  @Test
  public void testAttributeValueCharacterReferences () throws Exception
  {
    // white space from character references is not normalised
    assertEquals ("1\t2\n3\r4 ", _attrValue ("<a x='1&#9;2&#10;3&#13;4&#32;'/>", 0));
    assertEquals ("<&>\"'", _attrValue ("<a x='&lt;&amp;&gt;&quot;&apos;'/>", 0));
    assertEquals ("\"'", _attrValue ("<a x=\"&quot;'\"/>", 0));
    assertEquals ("'\"", _attrValue ("<a x='&apos;\"'/>", 0));
    assertEquals ("😀", _attrValue ("<a x='&#x1F600;'/>", 0));
  }

  @Test
  public void testAttributeValueEntities () throws Exception
  {
    // the example of XML 1.0 section 3.3.3
    final String sDtd = "<!DOCTYPE r [\n" +
                        "<!ENTITY d '&#xD;'>\n" +
                        "<!ENTITY a '&#xA;'>\n" +
                        "<!ENTITY da '&#xD;&#xA;'>\n" +
                        "<!ATTLIST r c CDATA #IMPLIED n NMTOKENS #IMPLIED c2 CDATA #IMPLIED n2 NMTOKENS #IMPLIED>\n" +
                        "]>";
    final String sXml = sDtd +
                        "<r c='&d;&d;A&a;&#x20;&a;B&da;' n='&d;&d;A&a;&#x20;&a;B&da;'" +
                        " c2='&#xD;&#xD;A&#xA;&#xA;B&#xD;&#xA;' n2='&#xD;&#xD;A&#xA;&#xA;B&#xD;&#xA;'/>";
    assertEquals ("  A   B  ", _attrValue (sXml, 0));
    assertEquals ("A B", _attrValue (sXml, 1));
    assertEquals ("\r\rA\n\nB\r\n", _attrValue (sXml, 2));
    assertEquals ("\r\rA\n\nB\r\n", _attrValue (sXml, 3));

    // a tab in an entity value
    assertEquals ("a b", _attrValue ("<!DOCTYPE r [<!ENTITY t 'a\tb'>]><r x='&t;'/>", 0));
    // nested entities
    assertEquals ("[x y]", _attrValue ("<!DOCTYPE r [<!ENTITY i 'x\ny'><!ENTITY o '[&i;]'>]><r x='&o;'/>", 0));
  }

  @Test
  public void testAttributeValueInEntityReplacementText () throws Exception
  {
    // XML 1.0 appendix D: a character reference expanded in the entity value is a literal CR in the
    // replacement text and becomes a space; a doubly escaped one stays a CR
    _assertTokens ("<!DOCTYPE a [<!ENTITY e \"<b x='1&#13;2'/>\">]><a>&e;</a>",
                   "DOCTYPE",
                   "<a>",
                   "<b x=\"1 2\">",
                   "</b>",
                   "</a>",
                   "EOD");
    _assertTokens ("<!DOCTYPE a [<!ENTITY e \"<b x='1&#38;#13;2'/>\">]><a>&e;</a>",
                   "DOCTYPE",
                   "<a>",
                   "<b x=\"1\r2\">",
                   "</b>",
                   "</a>",
                   "EOD");
  }

  @Test
  public void testTokenizedAttributeTypes () throws Exception
  {
    final String sDtd = "<!DOCTYPE r [<!ATTLIST r id ID #IMPLIED t NMTOKEN #IMPLIED e (x|y) #IMPLIED c CDATA #IMPLIED" +
                        " d NMTOKENS '  p   q  '>]>";
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source (sDtd + "<r id='  i1 ' t='\tt\n' e=' x ' c='  c  '/>"));
    assertEquals (XmlScanner.DOCTYPE, aScanner.next ());
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (5, aScanner.getAttributeCount ());
    assertEquals ("i1", aScanner.getAttributeValue (0));
    assertEquals ("ID", aScanner.getAttributeType (0));
    assertEquals ("t", aScanner.getAttributeValue (1));
    assertEquals ("NMTOKEN", aScanner.getAttributeType (1));
    assertEquals ("x", aScanner.getAttributeValue (2));
    // CDATA is not collapsed
    assertEquals ("  c  ", aScanner.getAttributeValue (3));
    assertEquals ("CDATA", aScanner.getAttributeType (3));
    // the default value is normalised in the declaration
    assertEquals ("p q", aScanner.getAttributeValue (4));
    assertEquals ("NMTOKENS", aScanner.getAttributeType (4));
    // the buffer view matches the string
    for (int i = 0; i < 5; i++)
      assertEquals (aScanner.getAttributeValue (i),
                    new String (aScanner.getAttributeValueBuffer (),
                                aScanner.getAttributeValueStart (i),
                                aScanner.getAttributeValueLength (i)));
  }

  @Test
  public void testTokenizedAttributeLineEnds () throws Exception
  {
    assertEquals ("a b", _attrValue ("<!DOCTYPE r [<!ATTLIST r n NMTOKENS #IMPLIED>]><r n=' a\r\n\r\nb\t'/>", 0));
  }
}
