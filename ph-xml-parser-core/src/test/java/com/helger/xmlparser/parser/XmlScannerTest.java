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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link XmlScanner} as a pull API: token sequences and the accessors of each token.
 *
 * @author Philip Helger
 */
public final class XmlScannerTest
{
  /** Collects all reported errors; fatal errors are collected as well */
  private static final class CollectingErrorHandler implements ErrorHandler
  {
    private final List <String> m_aWarnings = new ArrayList <> ();
    private final List <String> m_aErrors = new ArrayList <> ();
    private final List <SAXParseException> m_aFatals = new ArrayList <> ();

    public void warning (final SAXParseException ex)
    {
      m_aWarnings.add (ex.getMessage ());
    }

    public void error (final SAXParseException ex)
    {
      m_aErrors.add (ex.getMessage ());
    }

    public void fatalError (final SAXParseException ex)
    {
      m_aFatals.add (ex);
    }
  }

  @NonNull
  private static InputSource _bytes (@NonNull final String s, @NonNull final Charset aCharset)
  {
    return new InputSource (new NonBlockingByteArrayInputStream (s.getBytes (aCharset)));
  }

  @Test
  public void testTokenSequence () throws Exception
  {
    assertEquals (Arrays.asList ("C[c]",
                                 "PI[pi|data]",
                                 "<a x=\"1\" y=\"2\">",
                                 "T[t]",
                                 "<b>",
                                 "</b>",
                                 "T[c]",
                                 "</a>",
                                 "C[e]",
                                 "EOD"),
                  ScannerTestHelper.tokens ("<?xml version=\"1.0\"?><!--c--><?pi data?><a x=\"1\" y='2'>t<b/><![CDATA[c]]></a><!--e-->"));
  }

  @Test
  public void testTokenSequenceWhiteSpaceOutsideRoot () throws Exception
  {
    // white space in the prolog and epilog is not reported
    assertEquals (Arrays.asList ("<a>", "T[ ]", "</a>", "EOD"), ScannerTestHelper.tokens ("\n <a> </a>\n \n"));
  }

  @Test
  public void testEndDocumentRepeats () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source ("<a/>"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (XmlScanner.END_ELEMENT, aScanner.next ());
    assertEquals (XmlScanner.END_DOCUMENT, aScanner.next ());
    assertEquals (XmlScanner.END_DOCUMENT, aScanner.next ());
    assertEquals (XmlScanner.END_DOCUMENT, aScanner.next ());
  }

  @Test
  public void testTokenConstantsAreDistinct ()
  {
    final int [] aTokens = { XmlScanner.START_ELEMENT,
                             XmlScanner.END_ELEMENT,
                             XmlScanner.CHARACTERS,
                             XmlScanner.COMMENT,
                             XmlScanner.PROCESSING_INSTRUCTION,
                             XmlScanner.START_CDATA,
                             XmlScanner.END_CDATA,
                             XmlScanner.DOCTYPE,
                             XmlScanner.START_ENTITY,
                             XmlScanner.END_ENTITY,
                             XmlScanner.SKIPPED_ENTITY,
                             XmlScanner.END_DOCUMENT };
    for (int i = 0; i < aTokens.length; i++)
    {
      // 0 is used internally for "no token"
      assertTrue (aTokens[i] != 0);
      for (int j = 0; j < i; j++)
        assertTrue (aTokens[i] != aTokens[j]);
    }
  }

  @Test
  public void testCDataWithoutBoundaries () throws Exception
  {
    // without boundaries the content of a CDATA section is plain text, an empty one gives nothing
    assertEquals (Arrays.asList ("<a>", "T[x<y&]", "T[z]", "</a>", "EOD"),
                  ScannerTestHelper.tokens ("<a><![CDATA[x<y&]]><![CDATA[]]>z</a>"));
  }

  @Test
  public void testCDataBoundaries () throws Exception
  {
    final XmlParserSettings aSettings = new XmlParserSettings ().setReportCDataBoundaries (true);
    assertEquals (Arrays.asList ("<a>", "<![CDATA[", "T[x<y]", "]]>", "<![CDATA[", "]]>", "</a>", "EOD"),
                  ScannerTestHelper.tokens (aSettings, "<a><![CDATA[x<y]]><![CDATA[]]></a>"));

    final XmlScanner aScanner = ScannerTestHelper.createScanner (aSettings);
    aScanner.setInput (ScannerTestHelper.source ("<a>t<![CDATA[c]]></a>"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (XmlScanner.CHARACTERS, aScanner.next ());
    assertFalse (aScanner.isInCData ());
    assertEquals (XmlScanner.START_CDATA, aScanner.next ());
    assertEquals (XmlScanner.CHARACTERS, aScanner.next ());
    assertTrue (aScanner.isInCData ());
    assertEquals ("c", aScanner.getText ());
    assertEquals (XmlScanner.END_CDATA, aScanner.next ());
    assertFalse (aScanner.isInCData ());
    assertEquals (XmlScanner.END_ELEMENT, aScanner.next ());
  }

  @Test
  public void testElementAndNamespaceAccessors () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source ("<p:a xmlns:p=\"urn:p\" xmlns=\"urn:d\" p:x=\"1\" y='2'><b/></p:a>"));
    assertEquals (0, aScanner.getDepth ());

    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    final XmlName aName = aScanner.getElementName ();
    assertEquals ("p:a", aName.getQName ());
    assertEquals ("p", aName.getPrefix ());
    assertEquals ("a", aName.getLocalName ());
    assertEquals ("urn:p", aScanner.getElementURI ());
    assertEquals (1, aScanner.getDepth ());
    // the namespace declarations are removed from the attribute list by default
    assertEquals (2, aScanner.getAttributeCount ());
    assertEquals ("p:x", aScanner.getAttributeName (0).getQName ());
    assertEquals ("urn:p", aScanner.getAttributeURI (0));
    assertEquals ("1", aScanner.getAttributeValue (0));
    assertTrue (aScanner.isAttributeSpecified (0));
    assertFalse (aScanner.isAttributeNamespaceDecl (0));
    assertEquals ("CDATA", aScanner.getAttributeType (0));
    assertNull (aScanner.getAttributeDecl (0));
    assertEquals ("y", aScanner.getAttributeName (1).getQName ());
    // the default namespace does not apply to attributes
    assertEquals ("", aScanner.getAttributeURI (1));
    assertEquals ("2", aScanner.getAttributeValue (1));
    // the value as range of the attribute buffer
    assertEquals ("2",
                  new String (aScanner.getAttributeValueBuffer (),
                              aScanner.getAttributeValueStart (1),
                              aScanner.getAttributeValueLength (1)));
    // the string is created once
    assertSame (aScanner.getAttributeValue (1), aScanner.getAttributeValue (1));

    assertEquals (2, aScanner.getNamespaceDeclCount ());
    assertEquals ("p", aScanner.getNamespaceDeclPrefix (0));
    assertEquals ("urn:p", aScanner.getNamespaceDeclURI (0));
    assertEquals ("", aScanner.getNamespaceDeclPrefix (1));
    assertEquals ("urn:d", aScanner.getNamespaceDeclURI (1));
    assertEquals ("urn:p", aScanner.getNamespaceURI ("p"));
    assertEquals ("urn:d", aScanner.getNamespaceURI (""));
    assertEquals (AbstractScannerBase.XML_NS_URI, aScanner.getNamespaceURI ("xml"));
    assertNull (aScanner.getNamespaceURI ("q"));

    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals ("b", aScanner.getElementName ().getQName ());
    assertEquals ("urn:d", aScanner.getElementURI ());
    assertEquals (2, aScanner.getDepth ());
    assertEquals (0, aScanner.getNamespaceDeclCount ());
    assertEquals (0, aScanner.getAttributeCount ());
    // bindings of the parent are in scope
    assertEquals ("urn:p", aScanner.getNamespaceURI ("p"));

    assertEquals (XmlScanner.END_ELEMENT, aScanner.next ());
    assertEquals ("b", aScanner.getElementName ().getQName ());
    assertEquals (2, aScanner.getDepth ());

    assertEquals (XmlScanner.END_ELEMENT, aScanner.next ());
    assertEquals ("p:a", aScanner.getElementName ().getQName ());
    assertEquals ("urn:p", aScanner.getElementURI ());
    assertEquals (1, aScanner.getDepth ());
    // the declarations are still available at the end tag (for endPrefixMapping)
    assertEquals (2, aScanner.getNamespaceDeclCount ());
    assertEquals ("p", aScanner.getNamespaceDeclPrefix (0));

    assertEquals (XmlScanner.END_DOCUMENT, aScanner.next ());
    assertEquals (0, aScanner.getDepth ());
    // out of scope now
    assertNull (aScanner.getNamespaceURI ("p"));
    assertEquals ("", aScanner.getNamespaceURI (""));
  }

  @Test
  public void testNamespaceURIsAreCanonical () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source ("<a xmlns='urn:x'><b xmlns='urn:x'/></a>"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    final String sURI1 = aScanner.getElementURI ();
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    final String sURI2 = aScanner.getElementURI ();
    assertEquals ("urn:x", sURI1);
    assertSame (sURI1, sURI2);
  }

  @Test
  public void testXmlPrefixIsPredeclared () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source ("<a xml:lang='en' xmlns:xml='http://www.w3.org/XML/1998/namespace'/>"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (1, aScanner.getAttributeCount ());
    assertEquals ("xml:lang", aScanner.getAttributeName (0).getQName ());
    assertEquals (AbstractScannerBase.XML_NS_URI, aScanner.getAttributeURI (0));
  }

  @Test
  public void testUndeclareDefaultNamespace () throws Exception
  {
    // xmlns="" is allowed in XML 1.0 (only prefixes cannot be undeclared)
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source ("<a xmlns='urn:x'><b xmlns=''/></a>"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals ("urn:x", aScanner.getElementURI ());
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals ("", aScanner.getElementURI ());
    assertEquals (1, aScanner.getNamespaceDeclCount ());
    assertEquals ("", aScanner.getNamespaceDeclPrefix (0));
    assertEquals ("", aScanner.getNamespaceDeclURI (0));
  }

  @Test
  public void testSameLocalNameDifferentNamespaces () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source ("<a xmlns:p='urn:p' xmlns:q='urn:q' p:x='1' q:x='2' x='3'/>"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (3, aScanner.getAttributeCount ());
    assertEquals ("urn:p", aScanner.getAttributeURI (0));
    assertEquals ("urn:q", aScanner.getAttributeURI (1));
    assertEquals ("", aScanner.getAttributeURI (2));
  }

  @Test
  public void testReportNamespaceAttributes () throws Exception
  {
    final String sXml = "<a xmlns:p='urn:p' xmlns='urn:d' p:x='1'/>";
    XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ().setReportNamespaceAttributes (true));
    aScanner.setInput (ScannerTestHelper.source (sXml));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (3, aScanner.getAttributeCount ());
    assertEquals ("xmlns:p", aScanner.getAttributeName (0).getQName ());
    assertTrue (aScanner.isAttributeNamespaceDecl (0));
    assertEquals ("", aScanner.getAttributeURI (0));
    assertEquals ("urn:p", aScanner.getAttributeValue (0));
    assertEquals ("xmlns", aScanner.getAttributeName (1).getQName ());
    assertTrue (aScanner.isAttributeNamespaceDecl (1));
    assertEquals ("", aScanner.getAttributeURI (1));
    assertFalse (aScanner.isAttributeNamespaceDecl (2));
    assertEquals ("urn:p", aScanner.getAttributeURI (2));
    assertEquals (2, aScanner.getNamespaceDeclCount ());

    // with xmlns-uris the declarations are in the xmlns namespace
    aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ().setReportNamespaceAttributes (true)
                                                                        .setXmlnsURIs (true));
    aScanner.setInput (ScannerTestHelper.source (sXml));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (3, aScanner.getAttributeCount ());
    assertEquals (AbstractScannerBase.XMLNS_NS_URI, aScanner.getAttributeURI (0));
    assertEquals (AbstractScannerBase.XMLNS_NS_URI, aScanner.getAttributeURI (1));
    assertEquals ("urn:p", aScanner.getAttributeURI (2));
  }

  @Test
  public void testNotNamespaceAware () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ().setNamespaceAware (false));
    // unbound prefixes and names that are no QNames are fine without namespace processing
    aScanner.setInput (ScannerTestHelper.source ("<p:a xmlns:p='urn:p' q:x='1' a:b:c='2' xmlns:r=''/>"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals ("p:a", aScanner.getElementName ().getQName ());
    assertEquals ("p", aScanner.getElementName ().getPrefix ());
    assertEquals ("", aScanner.getElementURI ());
    assertEquals (4, aScanner.getAttributeCount ());
    for (int i = 0; i < 4; i++)
    {
      assertFalse (aScanner.isAttributeNamespaceDecl (i));
      assertEquals ("", aScanner.getAttributeURI (i));
    }
    assertEquals ("xmlns:p", aScanner.getAttributeName (0).getQName ());
    assertEquals (0, aScanner.getNamespaceDeclCount ());
    assertEquals (XmlScanner.END_ELEMENT, aScanner.next ());
    assertEquals (XmlScanner.END_DOCUMENT, aScanner.next ());
  }

  @Test
  public void testTextAccessors () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source ("<a>hello<!-- x - y --></a>"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (XmlScanner.CHARACTERS, aScanner.next ());
    assertEquals ("hello", aScanner.getText ());
    assertEquals (5, aScanner.getTextLength ());
    assertEquals ("hello", new String (aScanner.getTextBuffer (), aScanner.getTextStart (), aScanner.getTextLength ()));
    assertFalse (aScanner.isIgnorableWhitespace ());
    assertFalse (aScanner.isInCData ());
    assertEquals (XmlScanner.COMMENT, aScanner.next ());
    assertEquals (" x - y ", aScanner.getText ());
    assertEquals (" x - y ",
                  new String (aScanner.getTextBuffer (), aScanner.getTextStart (), aScanner.getTextLength ()));
    assertEquals (XmlScanner.END_ELEMENT, aScanner.next ());
  }

  @Test
  public void testProcessingInstructions () throws Exception
  {
    assertEquals (Arrays.asList ("PI[t|some  data ]", "PI[e|]", "<a>", "PI[in|x?y>z]", "</a>", "PI[after|]", "EOD"),
                  ScannerTestHelper.tokens ("<?t  some  data ?><?e?><a><?in x?y>z?></a><?after   ?>"));

    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source ("<?target data?><a/>"));
    assertEquals (XmlScanner.PROCESSING_INSTRUCTION, aScanner.next ());
    // names are interned
    assertSame ("target", aScanner.getPITarget ().getQName ());
    assertEquals ("data", aScanner.getPIData ());
  }

  @Test
  public void testCharacterReferences () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source ("<a>x&#x41;&#66;&#x1F600;</a>"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (XmlScanner.CHARACTERS, aScanner.next ());
    assertEquals ("x", aScanner.getText ());
    assertEquals (XmlScanner.CHARACTERS, aScanner.next ());
    assertEquals ("A", aScanner.getText ());
    assertEquals (XmlScanner.CHARACTERS, aScanner.next ());
    assertEquals ("B", aScanner.getText ());
    assertEquals (XmlScanner.CHARACTERS, aScanner.next ());
    assertEquals (2, aScanner.getTextLength ());
    assertEquals ("😀", aScanner.getText ());
    assertEquals (XmlScanner.END_ELEMENT, aScanner.next ());
  }

  @Test
  public void testPredefinedEntities () throws Exception
  {
    final String sXml = "<a>x&lt;&gt;&amp;&apos;&quot;y</a>";
    assertEquals (Arrays.asList ("<a>", "T[x]", "T[<]", "T[>]", "T[&]", "T[']", "T[\"]", "T[y]", "</a>", "EOD"),
                  ScannerTestHelper.tokens (sXml));
    // entity boundaries alone do not report predefined entities
    assertEquals (Arrays.asList ("<a>", "T[x]", "T[<]", "T[>]", "T[&]", "T[']", "T[\"]", "T[y]", "</a>", "EOD"),
                  ScannerTestHelper.tokens (new XmlParserSettings ().setReportEntityBoundaries (true), sXml));
    // predefined entities alone have no effect
    assertEquals (Arrays.asList ("<a>", "T[x]", "T[<]", "T[>]", "T[&]", "T[']", "T[\"]", "T[y]", "</a>", "EOD"),
                  ScannerTestHelper.tokens (new XmlParserSettings ().setReportPredefinedEntities (true), sXml));
    assertEquals (Arrays.asList ("<a>",
                                 "START_ENTITY(lt)",
                                 "T[<]",
                                 "END_ENTITY(lt)",
                                 "START_ENTITY(amp)",
                                 "T[&]",
                                 "END_ENTITY(amp)",
                                 "</a>",
                                 "EOD"),
                  ScannerTestHelper.tokens (new XmlParserSettings ().setReportEntityBoundaries (true)
                                                                    .setReportPredefinedEntities (true),
                                            "<a>&lt;&amp;</a>"));
  }

  @Test
  public void testInternalEntity () throws Exception
  {
    final String sXml = "<!DOCTYPE a [<!ENTITY e 'x<b/>y'>]><a>&e;</a>";
    assertEquals (Arrays.asList ("DOCTYPE", "<a>", "T[x]", "<b>", "</b>", "T[y]", "</a>", "EOD"),
                  ScannerTestHelper.tokens (sXml));
    assertEquals (Arrays.asList ("DOCTYPE",
                                 "<a>",
                                 "START_ENTITY(e)",
                                 "T[x]",
                                 "<b>",
                                 "</b>",
                                 "T[y]",
                                 "END_ENTITY(e)",
                                 "</a>",
                                 "EOD"),
                  ScannerTestHelper.tokens (new XmlParserSettings ().setReportEntityBoundaries (true), sXml));
  }

  @Test
  public void testNestedEntities () throws Exception
  {
    final String sXml = "<!DOCTYPE a [<!ENTITY i 'in'><!ENTITY o '[&i;]'>]><a>&o;</a>";
    assertEquals (Arrays.asList ("DOCTYPE", "<a>", "T[[in]]", "</a>", "EOD"),
                  ScannerTestHelper.merge (ScannerTestHelper.tokens (sXml)));
    assertEquals (Arrays.asList ("DOCTYPE",
                                 "<a>",
                                 "START_ENTITY(o)",
                                 "T[[]",
                                 "START_ENTITY(i)",
                                 "T[in]",
                                 "END_ENTITY(i)",
                                 "T[]]",
                                 "END_ENTITY(o)",
                                 "</a>",
                                 "EOD"),
                  ScannerTestHelper.tokens (new XmlParserSettings ().setReportEntityBoundaries (true), sXml));
  }

  @Test
  public void testExternalEntityThroughResolver () throws Exception
  {
    final List <String> aResolved = new ArrayList <> ();
    final XmlParserSettings aSettings = new XmlParserSettings ().setReportEntityBoundaries (true)
                                                                .setEntityResolver ( (sPublicID, sSystemID) -> {
                                                                  aResolved.add (sPublicID + " " + sSystemID);
                                                                  return new InputSource (new NonBlockingStringReader ("<?xml version='1.0' encoding='UTF-8'?>ext<b/>"));
                                                                });
    assertEquals (Arrays.asList ("DOCTYPE",
                                 "<a>",
                                 "START_ENTITY(e)",
                                 "T[ext]",
                                 "<b>",
                                 "</b>",
                                 "END_ENTITY(e)",
                                 "</a>",
                                 "EOD"),
                  ScannerTestHelper.tokens (aSettings,
                                            "<!DOCTYPE a [<!ENTITY e PUBLIC 'pub' 'http://example.org/e.xml'>]><a>&e;</a>"));
    assertEquals (Arrays.asList ("pub http://example.org/e.xml"), aResolved);
  }

  @Test
  public void testSkippedExternalEntity () throws Exception
  {
    final XmlParserSettings aSettings = new XmlParserSettings ().setExternalGeneralEntities (false);
    assertEquals (Arrays.asList ("DOCTYPE", "<a>", "SKIP(e)", "</a>", "EOD"),
                  ScannerTestHelper.tokens (aSettings, "<!DOCTYPE a [<!ENTITY e SYSTEM 'e.xml'>]><a>&e;</a>"));
  }

  @Test
  public void testSkippedUndeclaredEntity () throws Exception
  {
    // undeclared, but the DTD has an external subset that was not read: not a well-formedness error
    final XmlParserSettings aSettings = new XmlParserSettings ().setLoadExternalDtd (false);
    assertEquals (Arrays.asList ("DOCTYPE", "<a>", "SKIP(u)", "</a>", "EOD"),
                  ScannerTestHelper.tokens (aSettings, "<!DOCTYPE a SYSTEM 'x.dtd'><a>&u;</a>"));
    // in an attribute value the reference is dropped
    assertEquals (Arrays.asList ("DOCTYPE", "<a x=\"12\">", "</a>", "EOD"),
                  ScannerTestHelper.tokens (aSettings, "<!DOCTYPE a SYSTEM 'x.dtd'><a x='1&u;2'/>"));
  }

  @Test
  public void testDoctype () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    assertNull (aScanner.getDtd ());
    aScanner.setInput (ScannerTestHelper.source ("<!--c--><!DOCTYPE a [<!ELEMENT a ANY>]><a/>"));
    assertNull (aScanner.getDtd ());
    assertEquals (XmlScanner.COMMENT, aScanner.next ());
    assertEquals (XmlScanner.DOCTYPE, aScanner.next ());
    assertNotNull (aScanner.getDtd ());
    assertEquals ("a", aScanner.getDtd ().getName ().getQName ());
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (XmlScanner.END_ELEMENT, aScanner.next ());
    assertEquals (XmlScanner.END_DOCUMENT, aScanner.next ());
    aScanner.reset ();
    assertNull (aScanner.getDtd ());
  }

  @Test
  public void testDefaultedAttributes () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source ("<!DOCTYPE a [<!ATTLIST a d CDATA 'def' t (u|v) 'v' x CDATA #IMPLIED>]><a x='1' t='u'/>"));
    assertEquals (XmlScanner.DOCTYPE, aScanner.next ());
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (3, aScanner.getAttributeCount ());
    assertEquals ("x", aScanner.getAttributeName (0).getQName ());
    assertTrue (aScanner.isAttributeSpecified (0));
    assertEquals ("CDATA", aScanner.getAttributeType (0));
    assertNotNull (aScanner.getAttributeDecl (0));
    assertEquals ("t", aScanner.getAttributeName (1).getQName ());
    assertEquals ("u", aScanner.getAttributeValue (1));
    assertTrue (aScanner.isAttributeSpecified (1));
    assertEquals ("d", aScanner.getAttributeName (2).getQName ());
    assertEquals ("def", aScanner.getAttributeValue (2));
    assertFalse (aScanner.isAttributeSpecified (2));
    assertEquals ("def",
                  new String (aScanner.getAttributeValueBuffer (),
                              aScanner.getAttributeValueStart (2),
                              aScanner.getAttributeValueLength (2)));
  }

  @Test
  public void testDeclaredEncodingAndVersion () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());

    aScanner.setInput (_bytes ("<?xml version=\"1.0\" encoding=\"ISO-8859-1\" standalone=\"yes\"?><a>ä</a>",
                               StandardCharsets.ISO_8859_1));
    assertTrue (aScanner.hasXmlDeclaration ());
    assertEquals ("ISO-8859-1", aScanner.getDeclaredEncoding ());
    assertEquals ("1.0", aScanner.getXMLVersion ());
    assertTrue (aScanner.isStandalone ());
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (XmlScanner.CHARACTERS, aScanner.next ());
    assertEquals ("ä", aScanner.getText ());

    // no declaration: UTF-8 is detected, but nothing is declared
    aScanner.setInput (_bytes ("<a/>", StandardCharsets.UTF_8));
    assertFalse (aScanner.hasXmlDeclaration ());
    assertNull (aScanner.getDeclaredEncoding ());
    assertEquals ("UTF-8", aScanner.getDocumentEncoding ());
    assertEquals ("1.0", aScanner.getXMLVersion ());
    assertFalse (aScanner.isStandalone ());

    // declaration without encoding
    aScanner.setInput (_bytes ("<?xml version='1.0' standalone='no'?><a/>", StandardCharsets.UTF_8));
    assertTrue (aScanner.hasXmlDeclaration ());
    assertNull (aScanner.getDeclaredEncoding ());
    assertFalse (aScanner.isStandalone ());

    // a character stream has no document encoding
    aScanner.setInput (ScannerTestHelper.source ("<a/>"));
    assertNull (aScanner.getDocumentEncoding ());
    assertNull (aScanner.getDeclaredEncoding ());

    // version 1.1 is reported as such but parsed as 1.0
    aScanner.setInput (ScannerTestHelper.source ("<?xml version='1.1'?><a/>"));
    assertEquals ("1.1", aScanner.getXMLVersion ());
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
  }

  @Test
  public void testResetAndReuse () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setInput (ScannerTestHelper.source ("<a><b>text"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    final XmlName aNameA = aScanner.getElementName ();
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (2, aScanner.getDepth ());
    // abandon the document in the middle
    aScanner.reset ();
    assertEquals (0, aScanner.getDepth ());

    aScanner.setInput (ScannerTestHelper.source ("<a x='1'>second</a>"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    // the symbol table is kept: the same name instance
    assertSame (aNameA, aScanner.getElementName ());
    assertEquals (1, aScanner.getDepth ());
    assertEquals (1, aScanner.getAttributeCount ());
    assertEquals (XmlScanner.CHARACTERS, aScanner.next ());
    assertEquals ("second", aScanner.getText ());
    assertEquals (XmlScanner.END_ELEMENT, aScanner.next ());
    assertEquals (XmlScanner.END_DOCUMENT, aScanner.next ());

    // setInput resets as well
    assertEquals (Arrays.asList ("DOCTYPE", "<c>", "</c>", "EOD"),
                  ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source ("<!DOCTYPE c><c/>")));
    // no DTD state survives
    assertEquals (Arrays.asList ("<d>", "</d>", "EOD"),
                  ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source ("<d/>")));
    assertNull (aScanner.getDtd ());
  }

  @Test
  public void testReuseAfterFatalError () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    final String [] aBad = { "<a></b>",
                             "<!DOCTYPE a [<!ENTITY e '<b>'>]><a>&e;</a>",
                             "<!DOCTYPE a [<!ENTITY e '&#0;'>]><a>&e;</a>",
                             "<a xmlns:p='urn:p'><p:b>&undefined;</p:b></a>" };
    for (final String sBad : aBad)
    {
      try
      {
        ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source (sBad));
        fail (sBad);
      }
      catch (final SAXParseException ex)
      {
        // expected
      }
      // the same scanner parses the next document without any left-overs
      assertEquals (Arrays.asList ("<a>", "T[ok]", "</a>", "EOD"),
                    ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source ("<a>ok</a>")));
      assertNull (aScanner.getNamespaceURI ("p"));
    }
  }

  @Test
  public void testReuseOfEntityAfterFatalError () throws Exception
  {
    // an entity of the first document was in use when the error occurred
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    try
    {
      ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source ("<!DOCTYPE a [<!ENTITY e '<b>'>]><a>&e;</a>"));
      fail ();
    }
    catch (final SAXParseException ex)
    {
      // expected
    }
    assertEquals (Arrays.asList ("DOCTYPE", "<a>", "<b>", "</b>", "<b>", "</b>", "</a>", "EOD"),
                  ScannerTestHelper.tokens (aScanner,
                                            ScannerTestHelper.source ("<!DOCTYPE a [<!ENTITY e '<b/>'>]><a>&e;&e;</a>")));
  }

  @Test
  public void testFatalErrorGoesToErrorHandler () throws Exception
  {
    final CollectingErrorHandler aEH = new CollectingErrorHandler ();
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner.setErrorHandler (aEH);
    assertSame (aEH, aScanner.getErrorHandler ());
    try
    {
      ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source ("<a></b>"));
      fail ();
    }
    catch (final SAXParseException ex)
    {
      assertEquals (1, aEH.m_aFatals.size ());
      assertSame (ex, aEH.m_aFatals.get (0));
    }
  }

  @Test
  public void testIgnorableWhitespace () throws Exception
  {
    final String sXml = "<!DOCTYPE a [<!ELEMENT a (b)*><!ELEMENT b EMPTY><!ELEMENT c (#PCDATA)>]><a>\n <b/>&#32;<b/>\t</a>";
    final CollectingErrorHandler aEH = new CollectingErrorHandler ();
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ().setValidating (true));
    aScanner.setErrorHandler (aEH);
    // the character reference is never white space in element content (and is invalid there)
    assertEquals (Arrays.asList ("DOCTYPE", "<a>", "W[\n ]", "<b>", "</b>", "T[ ]", "<b>", "</b>", "W[\t]", "</a>", "EOD"),
                  ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source (sXml)));
    assertEquals (aEH.m_aErrors.toString (), 1, aEH.m_aErrors.size ());
    assertTrue (aEH.m_aFatals.isEmpty ());

    // a non validating parser reports ignorable white space as well (the DTD was read), but no errors
    final CollectingErrorHandler aEH2 = new CollectingErrorHandler ();
    final XmlScanner aScanner2 = ScannerTestHelper.createScanner (new XmlParserSettings ());
    aScanner2.setErrorHandler (aEH2);
    assertEquals (Arrays.asList ("DOCTYPE", "<a>", "W[\n ]", "<b>", "</b>", "T[ ]", "<b>", "</b>", "W[\t]", "</a>", "EOD"),
                  ScannerTestHelper.tokens (aScanner2, ScannerTestHelper.source (sXml)));
    assertTrue (aEH2.m_aErrors.isEmpty ());

    // in mixed content white space is never ignorable
    assertEquals (Arrays.asList ("DOCTYPE", "<c>", "T[ ]", "</c>", "EOD"),
                  ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source ("<!DOCTYPE c [<!ELEMENT c (#PCDATA)>]><c> </c>")));
  }

  @Test
  public void testTokensContinueAfterValidityErrors () throws Exception
  {
    final CollectingErrorHandler aEH = new CollectingErrorHandler ();
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ().setValidating (true));
    aScanner.setErrorHandler (aEH);
    assertEquals (Arrays.asList ("DOCTYPE", "<a>", "<c>", "T[x]", "</c>", "</a>", "EOD"),
                  ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source ("<!DOCTYPE a [<!ELEMENT a (b)>]><a><c>x</c></a>")));
    // c is not declared, and c is not allowed in a
    assertEquals (aEH.m_aErrors.toString (), 2, aEH.m_aErrors.size ());
    assertTrue (aEH.m_aFatals.isEmpty ());

    // no DTD at all
    aEH.m_aErrors.clear ();
    assertEquals (Arrays.asList ("<a>", "</a>", "EOD"),
                  ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source ("<a/>")));
    assertEquals (aEH.m_aErrors.toString (), 1, aEH.m_aErrors.size ());

    // without an error handler validity errors are silently ignored
    final XmlScanner aScanner2 = ScannerTestHelper.createScanner (new XmlParserSettings ().setValidating (true));
    assertEquals (Arrays.asList ("<a>", "</a>", "EOD"),
                  ScannerTestHelper.tokens (aScanner2, ScannerTestHelper.source ("<a/>")));
  }

  @Test
  public void testErrorHandlerMayStopOnValidityErrors () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ().setValidating (true));
    final SAXException aStop = new SAXException ("stop");
    aScanner.setErrorHandler (new ErrorHandler ()
    {
      public void warning (final SAXParseException ex)
      {}

      public void error (final SAXParseException ex) throws SAXException
      {
        throw aStop;
      }

      public void fatalError (final SAXParseException ex)
      {}
    });
    aScanner.setInput (ScannerTestHelper.source ("<!DOCTYPE a [<!ELEMENT a EMPTY>]><a>x</a>"));
    assertEquals (XmlScanner.DOCTYPE, aScanner.next ());
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    try
    {
      aScanner.next ();
      fail ();
    }
    catch (final SAXException ex)
    {
      assertSame (aStop, ex);
    }
  }

  @Test
  public void testLocation () throws Exception
  {
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ());
    final InputSource aSrc = ScannerTestHelper.source ("<a>\n  <b/>\r\n\r<c/></a>");
    aSrc.setSystemId ("http://example.org/doc.xml");
    aSrc.setPublicId ("-//pub");
    aScanner.setInput (aSrc);
    assertEquals ("http://example.org/doc.xml", aScanner.getSystemId ());
    assertEquals ("-//pub", aScanner.getPublicId ());
    assertEquals ("http://example.org/doc.xml", aScanner.getCurrentBaseURI ());
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (1, aScanner.getLineNumber ());
    assertEquals (4, aScanner.getColumnNumber ());
    assertEquals (XmlScanner.CHARACTERS, aScanner.next ());
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (2, aScanner.getLineNumber ());
    assertEquals (7, aScanner.getColumnNumber ());
    assertEquals (XmlScanner.END_ELEMENT, aScanner.next ());
    assertEquals (XmlScanner.CHARACTERS, aScanner.next ());
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    // CR LF and CR are one line end each
    assertEquals (4, aScanner.getLineNumber ());
    assertEquals (5, aScanner.getColumnNumber ());
  }

  @Test
  public void testGetters ()
  {
    final XmlParserSettings aSettings = new XmlParserSettings ();
    final SymbolTable aSymbols = new SymbolTable (16, 100);
    final XmlScanner aScanner = new XmlScanner (aSettings, aSymbols);
    assertSame (aSettings, aScanner.getSettings ());
    assertSame (aSymbols, aScanner.getSymbolTable ());
    assertNull (aScanner.getErrorHandler ());
  }

  @Test
  public void testSettingsAreReadOnce () throws Exception
  {
    // namespace awareness is fixed at construction time
    final XmlParserSettings aSettings = new XmlParserSettings ();
    final XmlScanner aScanner = ScannerTestHelper.createScanner (aSettings);
    aSettings.setNamespaceAware (false);
    assertEquals (Arrays.asList ("<p:a>", "</p:a>", "EOD"),
                  ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source ("<p:a xmlns:p='u'/>")));
  }

  /**
   * The limits are not copied by the constructor (see its Javadoc): a change before the parse is
   * effective.
   *
   * @throws Exception
   *         on error
   */
  @Test
  public void testLimitsAreReadWhenUsed () throws Exception
  {
    final XmlParserSettings aSettings = new XmlParserSettings ();
    final XmlScanner aScanner = ScannerTestHelper.createScanner (aSettings);
    aSettings.setMaxElementDepth (1);
    try
    {
      ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source ("<a><b/></a>"));
      fail ("The changed depth limit must apply");
    }
    catch (final SAXParseException ex)
    {
      assertTrue (ex.getMessage (), ex.getMessage ().contains ("depth"));
    }
  }

  @Test
  public void testSupplementaryNames () throws Exception
  {
    // U+10000 is a name start character
    assertEquals (Arrays.asList ("<\uD800\uDC00 \uD800\uDC01=\"1\">", "</\uD800\uDC00>", "EOD"),
                  ScannerTestHelper.tokens ("<\uD800\uDC00 \uD800\uDC01='1'/>"));
    // U+1D800 without prefix
    assertEquals (Arrays.asList ("<\uD836\uDC00>", "</\uD836\uDC00>", "EOD"),
                  ScannerTestHelper.tokens ("<\uD836\uDC00/>"));
  }

  @Test
  public void testPrefixedSupplementaryName () throws Exception
  {
    assertEquals (Arrays.asList ("<p:\uD836\uDC00>", "</p:\uD836\uDC00>", "EOD"),
                  ScannerTestHelper.tokens ("<p:\uD836\uDC00 xmlns:p='urn:p'/>"));
  }

  @Test
  public void testValidatingSupplementaryID () throws Exception
  {
    final CollectingErrorHandler aEH = new CollectingErrorHandler ();
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ().setValidating (true));
    aScanner.setErrorHandler (aEH);
    ScannerTestHelper.tokens (aScanner,
                              ScannerTestHelper.source ("<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a id ID #IMPLIED>]><a id='\uD836\uDC00'/>"));
    assertEquals (aEH.m_aErrors.toString (), 0, aEH.m_aErrors.size ());
  }
}
