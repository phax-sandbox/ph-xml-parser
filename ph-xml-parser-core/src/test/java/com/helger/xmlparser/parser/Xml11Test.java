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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.InputSource;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * XML 1.1 and Namespaces in XML 1.1 in {@link XmlScanner}: line ends, restricted characters,
 * character references, names, prefix undeclaration and the switch
 * {@link XmlParserSettings#setXml11Enabled(boolean)}.
 *
 * @author Philip Helger
 */
public final class Xml11Test
{
  private static final String DECL_11 = "<?xml version='1.1'?>";
  private static final String DECL_10 = "<?xml version='1.0'?>";
  private static final XmlParserSettings [] SETTINGS = { new XmlParserSettings (),
                                                         new XmlParserSettings ().setCharBufferSize (1),
                                                         new XmlParserSettings ().setCharBufferSize (2),
                                                         new XmlParserSettings ().setCharBufferSize (5),
                                                         new XmlParserSettings ().setFlavour (EParserFlavour.COMPACT) };
  private static final char [] RESTRICTED_SAMPLES = { 0x7F, 0x80, 0x84, 0x86, 0x9F };

  /**
   * Checks the merged token sequence with all settings, and with readers that return 1, 2 or 3
   * characters per call (line ends across chunks).
   */
  private static void _assertTokens (@NonNull final String sXml, @NonNull final String... aExpected) throws Exception
  {
    final List <String> aExpectedList = Arrays.asList (aExpected);
    for (final XmlParserSettings aSettings : SETTINGS)
      assertEquals ("Buffer size " + aSettings.getCharBufferSize (),
                    aExpectedList,
                    ScannerTestHelper.merge (ScannerTestHelper.tokens (aSettings, sXml)));
    for (int nChunk = 1; nChunk <= 3; nChunk++)
    {
      final InputSource aSrc = new InputSource (new ScannerTestHelper.ChunkedReader (new NonBlockingStringReader (sXml),
                                                                                     nChunk));
      assertEquals ("Chunk size " + nChunk,
                    aExpectedList,
                    ScannerTestHelper.merge (ScannerTestHelper.tokens (ScannerTestHelper.createScanner (new XmlParserSettings ()),
                                                                       aSrc)));
    }
  }

  private static void _assertError (@NonNull final String sXml)
  {
    for (final XmlParserSettings aSettings : SETTINGS)
      try
      {
        ScannerTestHelper.parseError (aSettings, sXml);
      }
      catch (final Exception ex)
      {
        throw new IllegalStateException (ex);
      }
  }

  @NonNull
  private static List <String> _tokensXml11Off (@NonNull final String sXml) throws Exception
  {
    return ScannerTestHelper.merge (ScannerTestHelper.tokens (new XmlParserSettings ().setXml11Enabled (false), sXml));
  }

  @Test
  public void testVersion () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source (DECL_11 + "<a/>"));
    assertEquals ("1.1", aScanner.getXMLVersion ());
    assertTrue (aScanner.m_bXml11);
    // the scanner is reused: the next document is XML 1.0 again
    aScanner.setInput (ScannerTestHelper.source ("<a>\u0085</a>"));
    assertFalse (aScanner.m_bXml11);
    // a version other than 1.1 is parsed as XML 1.0
    _assertTokens ("<?xml version='1.2'?><a>x\u0085y</a>", "<a>", "T[x\u0085y]", "</a>", "EOD");
    _assertError ("<?xml version='1.2'?><a>&#x1;</a>");
    // with the support switched off, 1.1 is parsed as XML 1.0 but still reported as 1.1
    final XmlScanner aOff = ScannerTestHelper.createScanner (new XmlParserSettings ().setXml11Enabled (false));
    aOff.setInput (ScannerTestHelper.source (DECL_11 + "<a/>"));
    assertEquals ("1.1", aOff.getXMLVersion ());
    assertFalse (aOff.m_bXml11);
  }

  @Test
  public void testLineEndsInContent () throws Exception
  {
    // NEL, LSEP, CR NEL, CR LF and CR are one line end each; CR LSEP are two
    _assertTokens (DECL_11 + "<a>1\u00852\u20283\r\u00854\r\n5\r6\r\u20287\r</a>",
                   "<a>",
                   "T[1\n2\n3\n4\n5\n6\n\n7\n]",
                   "</a>",
                   "EOD");
    // directly after the XML declaration (already in the buffer when the version is known)
    _assertTokens (DECL_11 + "\u0085\r\u0085<a/>\u2028", "<a>", "</a>", "EOD");
    // XML 1.0: NEL and LSEP are ordinary characters
    _assertTokens (DECL_10 + "<a>1\u00852\u20283\r\u00854</a>", "<a>", "T[1\u00852\u20283\n\u00854]", "</a>", "EOD");
    assertEquals (Arrays.asList ("<a>", "T[1\u00852\n\u0085]", "</a>", "EOD"),
                  _tokensXml11Off (DECL_11 + "<a>1\u00852\r\u0085</a>"));
  }

  @Test
  public void testLineEndsInMarkup () throws Exception
  {
    _assertTokens (DECL_11 + "<a x='1\u00852\u20283\r\u00854'/>", "<a x=\"1 2 3 4\">", "</a>", "EOD");
    // as white space in markup
    _assertTokens (DECL_11 + "<a\u0085x='1'\u2028/>", "<a x=\"1\">", "</a>", "EOD");
    _assertTokens (DECL_11 + "<a><!--x\u0085y\r\u0085z--></a>", "<a>", "C[x\ny\nz]", "</a>", "EOD");
    _assertTokens (DECL_11 + "<?p\u0085x\u2028y?><a/>", "PI[p|x\ny]", "<a>", "</a>", "EOD");
    _assertTokens (DECL_11 + "<a><![CDATA[x\u0085y\r\u2028z]]></a>", "<a>", "T[x\ny\n\nz]", "</a>", "EOD");
    _assertTokens (DECL_11 + "<!DOCTYPE a [<!ENTITY e 'x\u0085y'>]><a>&e;</a>", "DOCTYPE", "<a>", "T[x\ny]", "</a>", "EOD");
  }

  @Test
  public void testLineNumbers () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source (DECL_11 + "\u0085<a>\u2028\r\u0085<b/></a>"));
    while (aScanner.next () != XmlScanner.START_ELEMENT || !aScanner.getElementName ().getQName ().equals ("b"))
    {
      // skip
    }
    assertEquals (4, aScanner.getLineNumber ());
  }

  @Test
  public void testLineEndsInDeclarationAreErrors ()
  {
    // NEL and LSEP are not recognised before the end of the XML declaration (XML 1.1 section 2.11)
    _assertError ("<?xml version='1.1'\u0085?><a/>");
    _assertError ("<?xml\u0085version='1.1'?><a/>");
    _assertError ("<?xml version='1.1'\u2028encoding='UTF-8'?><a/>");
  }

  @Test
  public void testRestrictedCharacters () throws Exception
  {
    for (final char c : RESTRICTED_SAMPLES)
    {
      final String [] aDocs = { "<a>" + c + "</a>",
                                "<a x='" + c + "'/>",
                                "<a><!--" + c + "--></a>",
                                "<a><?p " + c + "?></a>",
                                "<a><![CDATA[" + c + "]]></a>",
                                "<!DOCTYPE a [<!ENTITY e '" + c + "'>]><a/>",
                                "<!DOCTYPE a [<!-- " + c + " -->]><a/>",
                                "<!DOCTYPE a [<!ATTLIST a x CDATA '" + c + "'>]><a/>",
                                "<!DOCTYPE a SYSTEM 'x" + c + "'><a/>" };
      for (final String sDoc : aDocs)
      {
        // a restricted character only as a character reference in XML 1.1
        _assertError (DECL_11 + sDoc);
        // allowed in XML 1.0 and in a document labelled 1.1 with the support switched off
        if (!sDoc.startsWith ("<!DOCTYPE a SYSTEM"))
        {
          ScannerTestHelper.tokens (DECL_10 + sDoc);
          _tokensXml11Off (DECL_11 + sDoc);
        }
      }
    }
    // the same after a non-ASCII character (the fast runs of comments, PIs and CDATA sections stop
    // at it)
    _assertTokens (DECL_11 + "<a><!--\u00E4\u00A0--><?p \u00E4\u00A0?><![CDATA[\u00E4\u00A0\uD800\uDC00]]></a>",
                   "<a>",
                   "C[\u00E4\u00A0]",
                   "PI[p|\u00E4\u00A0]",
                   "T[\u00E4\u00A0\uD800\uDC00]",
                   "</a>",
                   "EOD");
    _assertError (DECL_11 + "<a><![CDATA[\u00E4\u0080]]></a>");
    _assertError (DECL_11 + "<a><![CDATA[\uFFFE]]></a>");
    _assertError (DECL_11 + "<a><![CDATA[\uD800]]></a>");
    // control characters are still not allowed as text
    _assertError (DECL_11 + "<a>\u0001</a>");
    _assertError (DECL_11 + "<a x='\u0001'/>");
    _assertError (DECL_11 + "<a><!--\u0001--></a>");
    _assertError (DECL_11 + "<a><![CDATA[\u0001]]></a>");
  }

  @Test
  public void testCharacterReferences () throws Exception
  {
    _assertTokens (DECL_11 + "<a x='&#x1;&#x7F;&#9;'>&#x1;&#x1F;&#x80;&#133;</a>",
                   "<a x=\"\u0001\u007F\t\">",
                   "T[\u0001\u001F\u0080\u0085]",
                   "</a>",
                   "EOD");
    _assertError (DECL_11 + "<a>&#x0;</a>");
    _assertError (DECL_11 + "<a>&#xD800;</a>");
    _assertError (DECL_11 + "<a>&#xFFFE;</a>");
    _assertError (DECL_10 + "<a>&#x1;</a>");
    _assertError (DECL_11 + "<!DOCTYPE a [<!ENTITY e '&#x0;'>]><a/>");
    assertEquals ("The character reference refers to an invalid XML character (#x1)",
                  ScannerTestHelper.parseError (new XmlParserSettings ().setXml11Enabled (false), DECL_11 + "<a>&#x1;</a>")
                                   .getMessage ());
  }

  @Test
  public void testReplacementText () throws Exception
  {
    // control characters and restricted characters from character references in entity values:
    // literal in the replacement text, which is allowed
    _assertTokens (DECL_11 +
                   "<!DOCTYPE a [<!ENTITY e '&#x1;x&#x80;&#x9;'>" +
                   "<!ENTITY f '<b y=\"&#x2;&#x81;\">&#x3;<![CDATA[&#x4;&#x82;]]><!--&#x5;&#x83;--><?p &#x6;&#x84;?></b>'>" +
                   "]><a z='&e;'>&e;&f;</a>",
                   "DOCTYPE",
                   "<a z=\"\u0001x\u0080 \">",
                   "T[\u0001x\u0080\t]",
                   "<b y=\"\u0002\u0081\">",
                   "T[\u0003\u0004\u0082]",
                   "C[\u0005\u0083]",
                   "PI[p|\u0006\u0084]",
                   "</b>",
                   "</a>",
                   "EOD");
    // a character reference left in the replacement text (escaped in the literal) in an attribute
    _assertTokens (DECL_11 + "<!DOCTYPE a [<!ENTITY e '&#38;#x1;'>]><a x='&e;'/>", "DOCTYPE", "<a x=\"\u0001\">", "</a>", "EOD");
    _assertError (DECL_11 + "<!DOCTYPE a [<!ENTITY e '&#38;#x0;'>]><a x='&e;'/>");
  }

  @Test
  public void testExternalEntities () throws Exception
  {
    final String sDoc = "<!DOCTYPE a [<!ENTITY e SYSTEM 'e.xml'>]><a>&e;</a>";
    for (final String sEntity : new String [] { "x\u0085y", "<?xml encoding='UTF-8'?>x\u0085y", "<?xml version='1.0' encoding='UTF-8'?>x\u0085y" })
    {
      final XmlParserSettings aSettings = new XmlParserSettings ().setEntityResolver ( (sPublicID,
                                                                                         sSystemID) -> ScannerTestHelper.source (sEntity));
      // the rules of XML 1.1 apply to the whole document, also to XML 1.0 entities
      assertEquals (Arrays.asList ("DOCTYPE", "<a>", "T[x\ny]", "</a>", "EOD"),
                    ScannerTestHelper.merge (ScannerTestHelper.tokens (aSettings, DECL_11 + sDoc)));
      assertEquals (Arrays.asList ("DOCTYPE", "<a>", "T[x\u0085y]", "</a>", "EOD"),
                    ScannerTestHelper.merge (ScannerTestHelper.tokens (aSettings, DECL_10 + sDoc)));
    }
    // NEL in the text declaration
    final XmlParserSettings aBadDecl = new XmlParserSettings ().setEntityResolver ( (sPublicID,
                                                                                      sSystemID) -> ScannerTestHelper.source ("<?xml encoding='UTF-8'\u0085?>x"));
    ScannerTestHelper.parseError (aBadDecl, DECL_11 + sDoc);
    // restricted characters in an external entity
    final XmlParserSettings aRestricted = new XmlParserSettings ().setEntityResolver ( (sPublicID,
                                                                                         sSystemID) -> ScannerTestHelper.source ("x\u0080"));
    ScannerTestHelper.parseError (aRestricted, DECL_11 + sDoc);
    ScannerTestHelper.tokens (aRestricted, DECL_10 + sDoc);
  }

  @Test
  public void testNameRules () throws Exception
  {
    // U+2C00 is a name start character of the 5th edition (and XML 1.1), but not of the 4th
    final XmlParserSettings aFourth = new XmlParserSettings ().setNameRules (EXmlNameRules.FOURTH_EDITION);
    final String sDoc = "<\u2C00 \u2C00x='1'/>";
    ScannerTestHelper.parseError (aFourth, DECL_10 + sDoc);
    // an XML 1.1 document always has the name rules of XML 1.1
    assertEquals (Arrays.asList ("<\u2C00 \u2C00x=\"1\">", "</\u2C00>", "EOD"), ScannerTestHelper.tokens (aFourth, DECL_11 + sDoc));
    // and the next document has the configured rules again
    final XmlScanner aScanner = ScannerTestHelper.createScanner (aFourth);
    ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source (DECL_11 + sDoc));
    aScanner.setInput (ScannerTestHelper.source (DECL_10 + "<a/>"));
    assertEquals (EXmlNameRules.FOURTH_EDITION, aScanner.m_eNameRules);
  }

  @Test
  public void testPrefixUndeclaration () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source (DECL_11 + "<a xmlns:p='urn:p'><b xmlns:p=''><c/></b><p:d/></a>"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals ("urn:p", aScanner.getNamespaceURI ("p"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (1, aScanner.getNamespaceDeclCount ());
    assertEquals ("p", aScanner.getNamespaceDeclPrefix (0));
    assertEquals ("", aScanner.getNamespaceDeclURI (0));
    assertNull (aScanner.getNamespaceURI ("p"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertNull (aScanner.getNamespaceURI ("p"));
    // c, b end: the binding of a is in scope again
    aScanner.next ();
    aScanner.next ();
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals ("d", aScanner.getElementName ().getLocalName ());
    assertEquals ("urn:p", aScanner.getElementURI ());

    // an undeclared prefix is unbound
    _assertError (DECL_11 + "<a xmlns:p='urn:p'><b xmlns:p=''><p:c/></b></a>");
    _assertError (DECL_11 + "<a xmlns:p='urn:p'><b xmlns:p='' p:x='1'/></a>");
    // not in XML 1.0, nor for xml or xmlns
    _assertError (DECL_10 + "<a xmlns:p=''/>");
    _assertError (DECL_11 + "<a xmlns:xml=''/>");
    _assertError (DECL_11 + "<a xmlns:xmlns=''/>");
    ScannerTestHelper.parseError (new XmlParserSettings ().setXml11Enabled (false), DECL_11 + "<a xmlns:p=''/>");
  }
}
