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
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Well-formedness and namespace errors found by {@link XmlScanner}: every malformed input must be
 * rejected with a {@link SAXParseException}, independent of the flavour and the buffer size.
 *
 * @author Philip Helger
 */
public final class XmlScannerWellFormednessTest
{
  /** Malformed documents (XML 1.0 5th edition, Namespaces in XML 1.0 3rd edition) */
  private static final String [] MALFORMED = { "",
                                               " ",
                                               "<!-- only a comment -->",
                                               "<?pi only a PI?>",
                                               "text",
                                               "<a>",
                                               "<a",
                                               "<a></b>",
                                               "<a><b></a></b>",
                                               "</a>",
                                               "<a></a></a>",
                                               "<a/><b/>",
                                               "<a/>text",
                                               "<a/>\u0000",
                                               "<a x='1' x='2'/>",
                                               "<a x=1/>",
                                               "<a x/>",
                                               "<a x='1'y='2'/>",
                                               "<a x='1'y='2'></a>",
                                               "<a xmlns:p='u'p:x='1'/>",
                                               "<a xmlns:p='u'xmlns:q='v'/>",
                                               "<a x='1/>",
                                               "<a x='<'/>",
                                               "<a x='\u0001'/>",
                                               "<a x='&#0;'/>",
                                               "<a x='&#xD800;'/>",
                                               "<a x='&#xDFFF;'/>",
                                               "<a x='&#55296;'/>",
                                               "<a x='&#xFFFE;'/>",
                                               "<a x='&u;'/>",
                                               "<a x='&#60'/>",
                                               "<1a/>",
                                               "<\u00D7/>",
                                               "<\u0300/>",
                                               "<a\u037E/>",
                                               "<\uDB80\uDC00/>",
                                               "<a\uDB80\uDC00/>",
                                               "<a>]]></a>",
                                               "<a>x]]]>y</a>",
                                               "<a>\u0000</a>",
                                               "<a>\u0001</a>",
                                               "<a>\u001F</a>",
                                               "<a>￾</a>",
                                               "<a>￿</a>",
                                               "<a>\uD800</a>",
                                               "<a>\uD800x</a>",
                                               "<a>\uDC00</a>",
                                               "<a>&#0;</a>",
                                               "<a>&#x0;</a>",
                                               "<a>&#1;</a>",
                                               "<a>&#xD800;</a>",
                                               "<a>&#xDFFF;</a>",
                                               "<a>&#55296;</a>",
                                               "<a>&#xD83D;&#xDE00;</a>",
                                               "<a>&#xFFFE;</a>",
                                               "<a>&#xFFFF;</a>",
                                               "<a>&#x110000;</a>",
                                               "<a>&#99999999999;</a>",
                                               "<a>&#;</a>",
                                               "<a>&#x;</a>",
                                               "<a>&#65</a>",
                                               "<a>&#X41;</a>",
                                               "<a>&#x4G;</a>",
                                               "<a>&u;</a>",
                                               "<a>&e</a>",
                                               "<a>& e;</a>",
                                               "<a>&</a>",
                                               "<a><?xml version='1.0'?></a>",
                                               "<?xml version='1.0'?><?xml version='1.0'?><a/>",
                                               " <?xml version='1.0'?><a/>",
                                               "<a/><?xml version='1.0'?>",
                                               "<a><?xml x?></a>",
                                               "<a><?XML x?></a>",
                                               "<a><?Xml?></a>",
                                               "<!--c--><?xml version='1.0'?><a/>",
                                               "<?pi?><?xml version='1.0'?><a/>",
                                               "\n<?xml version='1.0'?><a/>",
                                               "<!DOCTYPE a [<?xml x?>]><a/>",
                                               "<!DOCTYPE a><?xml x?><a/>",
                                               "<!DOCTYPE a [<!ENTITY e '<?xml x?>'>]><a>&e;</a>",
                                               "<?XML x?><a/>",
                                               "<?xMl x?><a/>",
                                               "<?xml-stylesheet?><a/><?xml?>",
                                               "<?p:t x?><a/>",
                                               "<?t\u0001?><a/>",
                                               "<?t x",
                                               "<?xml version='2.0'?><a/>",
                                               "<?xml version='1'?><a/>",
                                               "<?xml encoding='UTF-8'?><a/>",
                                               "<?xml?><a/>",
                                               "<?xml ?><a/>",
                                               "<?xml encoding='UTF-8' version='1.0'?><a/>",
                                               "<?xml standalone='yes'?><a/>",
                                               "<?xml version=''?><a/>",
                                               "<?xml version='1.0' standalone='maybe'?><a/>",
                                               "<?xml version='1.0' standalone='YES'?><a/>",
                                               "<?xml version='1.0' standalone=''?><a/>",
                                               "<?xml version='1.0' standalone='yes '?><a/>",
                                               "<?xml version='1.0' foo='x'?><a/>",
                                               "<?xml version='1.0' encoding='UTF-8' foo='x'?><a/>",
                                               "<?xml version='1.0' encoding='UTF-8' standalone='no' foo='x'?><a/>",
                                               "<?xml version='1.0' version='1.0'?><a/>",
                                               "<?xml version='1.0' encoding='UTF-8' encoding='UTF-8'?><a/>",
                                               "<?xml version='1.0'standalone='yes'?><a/>",
                                               "<?xml version='1.0' encoding='UTF-8'standalone='yes'?><a/>",
                                               "<?xml version='1.0' Standalone='yes'?><a/>",
                                               "<?xml version='1.0' encoding=''?><a/>",
                                               "<?xml version='1.0' standalone='yes' encoding='UTF-8'?><a/>",
                                               "<?xml version='1.0'encoding='UTF-8'?><a/>",
                                               "<?xml version='1.0' encoding='a b'?><a/>",
                                               "<?xml version='1.0'><a/>",
                                               "<a/><!DOCTYPE a>",
                                               "<!DOCTYPE a><!DOCTYPE a><a/>",
                                               "<!DOCTYPE a [<!ENTITY e '<b>'>]><a>&e;</b></a>",
                                               "<!DOCTYPE a [<!ENTITY e '</a>'>]><a>&e;",
                                               "<!DOCTYPE a [<!ENTITY e '&e;'>]><a>&e;</a>",
                                               "<!DOCTYPE a [<!ENTITY e1 '&e2;'><!ENTITY e2 '&e1;'>]><a>&e1;</a>",
                                               "<!DOCTYPE a [<!ENTITY e '&e;'>]><a x='&e;'/>",
                                               "<!DOCTYPE a [<!NOTATION n SYSTEM 'n'><!ENTITY e SYSTEM 'x' NDATA n>]><a>&e;</a>",
                                               "<!DOCTYPE a [<!NOTATION n SYSTEM 'n'><!ENTITY e SYSTEM 'x' NDATA n>]><a x='&e;'/>",
                                               "<!DOCTYPE a [<!ENTITY e SYSTEM 'x'>]><a x='&e;'/>",
                                               "<!DOCTYPE a [<!ENTITY e '<'>]><a x='&e;'/>",
                                               "<!DOCTYPE a [<!ENTITY e 'x'>]><a>&u;</a>",
                                               "<a><!-- a -- b --></a>",
                                               "<a><!-- a ---></a>",
                                               "<a><!-- a </a>",
                                               "<a><!--\u0000--></a>",
                                               "<a><![CDATA[x</a>",
                                               "<a><![CDATA[\u0000]]></a>",
                                               "<a><![cdata[x]]></a>",
                                               "<a><!ELEMENT a ANY></a>",
                                               "<!ELEMENT a ANY><a/>",
                                               "<p:a/>",
                                               "<a p:x='1'/>",
                                               "<a><b xmlns:p='u'/><p:c/></a>",
                                               "<a xmlns:p=''/>",
                                               "<?xml version='1.1'?><a xmlns:p='u'><b xmlns:p=''><p:c/></b></a>",
                                               "<?xml version='1.1'?><a xmlns:p=''><b p:x='1'/></a>",
                                               "<a xmlns:xml='urn:x'/>",
                                               "<a xmlns:p='http://www.w3.org/XML/1998/namespace'/>",
                                               "<a xmlns='http://www.w3.org/XML/1998/namespace'/>",
                                               "<a xmlns:xmlns='urn:x'/>",
                                               "<a xmlns:xmlns='http://www.w3.org/2000/xmlns/'/>",
                                               "<a xmlns:p='http://www.w3.org/2000/xmlns/'/>",
                                               "<a xmlns='http://www.w3.org/2000/xmlns/'/>",
                                               "<xmlns:a/>",
                                               "<a:b:c xmlns:a='u'/>",
                                               "<:a/>",
                                               "<a: xmlns:a='u'/>",
                                               "<a xmlns:p='u' x:='1'/>",
                                               "<a xmlns:p:q='u'/>",
                                               "<a xmlns:p='u' xmlns:q='u' p:x='1' q:x='2'/>",
                                               "<a xmlns:p='u' xmlns:p='v'/>",
                                               "<!DOCTYPE a [<!ENTITY a:b 'x'>]><a/>",
                                               "<!DOCTYPE a [<!ENTITY e 'x'>]><a>&e;</a>&e;" };

  /** Well-formed documents that are similar to malformed ones */
  private static final String [] WELL_FORMED = { "<a></a >",
                                                 "<a x=']]>'/>",
                                                 "<a x='>'/>",
                                                 "<a x='&#60;'/>",
                                                 "<a>&#60;&#x10FFFF;&#xFFFD;&#xE000;&#x20;</a>",
                                                 "<a>]]</a>",
                                                 "<a>] ]></a>",
                                                 "<a>😀</a>",
                                                 "<\uD83D\uDE00/>",
                                                 "<a><\u09EA/></a>",
                                                 "<a\uD83D\uDE00/>",
                                                 "<\uD800\uDC00x/>",
                                                 "<a \u09EA='1' \uD83D\uDE00='2'/>",
                                                 "<?\uD83D\uDE00 x?><a/>",
                                                 "<a\u00B7\u0300\u203F/>",
                                                 "<?xml-stylesheet href='x'?><a/>",
                                                 "<?xmlx?><a/>",
                                                 "<?xm?><a/>",
                                                 "<a><!-- a - b --></a>",
                                                 "<a><!----></a>",
                                                 "<a xml:lang='en' xml:space='preserve'/>",
                                                 "<a xmlns:xml='http://www.w3.org/XML/1998/namespace'/>",
                                                 "<a xmlns=''/>",
                                                 "<a xmlns:p='u' p:x='1' x='2'/>",
                                                 "<a xmlns='u' xmlns:p='u' x='1' p:x='2'/>",
                                                 "<?xml version='1.0' encoding='UTF-8' standalone='yes'?><a/>",
                                                 "<?xml version = '1.0' ?><a/>",
                                                 "<?xml version='1.5'?><a/>",
                                                 "<!DOCTYPE a [<!ENTITY lt '&#38;#60;'>]><a>&lt;</a>",
                                                 "<!DOCTYPE a><a/>",
                                                 "<a/>\n<!-- c -->\n<?pi?>\n" };

  private static final XmlParserSettings [] SETTINGS = { new XmlParserSettings (),
                                                         new XmlParserSettings ().setFlavour (EParserFlavour.COMPACT),
                                                         new XmlParserSettings ().setCharBufferSize (1),
                                                         new XmlParserSettings ().setCharBufferSize (3) };

  @NonNull
  private static InputSource _byteSource (@NonNull final String sXml)
  {
    return new InputSource (new NonBlockingByteArrayInputStream (sXml.getBytes (StandardCharsets.UTF_8)));
  }

  @Test
  public void testMalformedDocumentsAreRejected () throws Exception
  {
    final List <String> aAccepted = new ArrayList <> ();
    for (final XmlParserSettings aSettings : SETTINGS)
      for (final String sXml : MALFORMED)
        try
        {
          ScannerTestHelper.tokens (aSettings, sXml);
          aAccepted.add (sXml + " (buffer size " + aSettings.getCharBufferSize () + ")");
        }
        catch (final SAXParseException ex)
        {
          assertTrue (sXml, ex.getLineNumber () >= 1);
          assertTrue (sXml, ex.getColumnNumber () >= 1);
        }
    assertTrue ("Accepted malformed documents: " + aAccepted, aAccepted.isEmpty ());
  }

  @Test
  public void testWellFormedDocumentsAreAccepted () throws Exception
  {
    for (final XmlParserSettings aSettings : SETTINGS)
      for (final String sXml : WELL_FORMED)
        try
        {
          ScannerTestHelper.tokens (aSettings, sXml);
        }
        catch (final SAXException ex)
        {
          throw new AssertionError ("Rejected well-formed document " + sXml + ": " + ex.getMessage (), ex);
        }
  }

  @Test
  public void testMalformedDocumentsAreRejectedFromBytes () throws Exception
  {
    // with a byte stream the XML declaration is read by the encoding detection first
    final List <String> aAccepted = new ArrayList <> ();
    for (final XmlParserSettings aSettings : SETTINGS)
      for (final String sXml : MALFORMED)
      {
        // lone surrogates cannot be encoded in UTF-8 (they become '?')
        if (!new String (sXml.getBytes (StandardCharsets.UTF_8), StandardCharsets.UTF_8).equals (sXml))
          continue;
        try
        {
          ScannerTestHelper.tokens (ScannerTestHelper.createScanner (aSettings), _byteSource (sXml));
          aAccepted.add (sXml + " (buffer size " + aSettings.getCharBufferSize () + ")");
        }
        catch (final SAXParseException ex)
        {
          assertTrue (sXml, ex.getLineNumber () >= 1);
          assertTrue (sXml, ex.getColumnNumber () >= 1);
        }
      }
    assertTrue ("Accepted malformed documents: " + aAccepted, aAccepted.isEmpty ());
  }

  @Test
  public void testWellFormedDocumentsAreAcceptedFromBytes () throws Exception
  {
    for (final XmlParserSettings aSettings : SETTINGS)
      for (final String sXml : WELL_FORMED)
        try
        {
          ScannerTestHelper.tokens (ScannerTestHelper.createScanner (aSettings), _byteSource (sXml));
        }
        catch (final SAXException ex)
        {
          throw new AssertionError ("Rejected well-formed document " + sXml + ": " + ex.getMessage (), ex);
        }
  }

  @Test
  public void testNamespaceErrorsAreNotCheckedWithoutNamespaces () throws Exception
  {
    final XmlParserSettings aSettings = new XmlParserSettings ().setNamespaceAware (false);
    for (final String sXml : new String [] { "<p:a/>",
                                             "<a xmlns:p=''/>",
                                             "<a:b:c/>",
                                             "<:a/>",
                                             "<a xmlns:xmlns='urn:x'/>",
                                             "<?p:t x?><a/>",
                                             "<a xmlns:p='u' xmlns:q='u' p:x='1' q:x='2'/>" })
      ScannerTestHelper.tokens (aSettings, sXml);
  }

  private static void _assertAllRejected (@NonNull final String... aDocs) throws Exception
  {
    final List <String> aAccepted = new ArrayList <> ();
    for (final XmlParserSettings aSettings : SETTINGS)
      for (final String sXml : aDocs)
        try
        {
          ScannerTestHelper.tokens (aSettings, sXml);
          aAccepted.add (sXml + " (buffer size " + aSettings.getCharBufferSize () + ")");
        }
        catch (final SAXParseException ex)
        {
          // expected
        }
    assertTrue ("Accepted malformed documents: " + aAccepted, aAccepted.isEmpty ());
  }

  @Test
  public void testMalformedReferenceInEntityReplacementTextInAttributeValue () throws Exception
  {
    // '&#38;' in an entity value puts a '&' into the replacement text; when the entity is referenced
    // in an attribute value, the replacement text must be well-formed (section 4.3.2), so a '&' not
    // followed by a name is a fatal error
    _assertAllRejected ("<!DOCTYPE a [<!ENTITY e '&#38; x;'>]><a b='&e;'/>",
                        "<!DOCTYPE a [<!ENTITY e '&#38;;'>]><a b='&e;'/>",
                        "<!DOCTYPE a [<!ENTITY e '&#38;1x;'>]><a b='&e;'/>");
  }

  @Test
  public void testMalformedReferenceInEntityReplacementTextInAttributeValueWithPEReference () throws Exception
  {
    // parameter entity references only make an undeclared entity a validity error (WFC: Entity
    // Declared), a malformed reference stays a fatal error
    _assertAllRejected ("<!DOCTYPE a [<!ENTITY % p ''>%p;<!ENTITY e '&#38; x;'>]><a b='&e;'/>",
                        "<!DOCTYPE a [<!ENTITY % p ''>%p;<!ENTITY e '&#38;;'>]><a b='&e;'/>",
                        "<!DOCTYPE a [<!ENTITY % p ''>%p;<!ENTITY e '&#38;1x;'>]><a b='&e;'/>");
  }

  @NonNull
  private static SAXParseException _error (@NonNull final String sXml) throws Exception
  {
    return ScannerTestHelper.parseError (sXml);
  }

  @Test
  public void testErrorLocation () throws Exception
  {
    SAXParseException ex = _error ("<a>\n<b>\n</a>");
    assertEquals (3, ex.getLineNumber ());
    assertEquals (4, ex.getColumnNumber ());

    ex = _error ("<a>\n  ]]></a>");
    assertEquals (2, ex.getLineNumber ());
    assertEquals (3, ex.getColumnNumber ());

    ex = _error ("<a>\r\nxy\u0001</a>");
    assertEquals (2, ex.getLineNumber ());
    assertEquals (3, ex.getColumnNumber ());

    // after the complete start tag
    ex = _error ("<a x='1'\n x='2'/>");
    assertEquals (2, ex.getLineNumber ());
    assertEquals (9, ex.getColumnNumber ());

    ex = _error ("<a/>\n\n<b/>");
    assertEquals (3, ex.getLineNumber ());
  }

  @Test
  public void testErrorLocationHasSystemID () throws Exception
  {
    final InputSource aSrc = new InputSource (new NonBlockingStringReader ("<a>\n&u;</a>"));
    aSrc.setSystemId ("http://example.org/doc.xml");
    aSrc.setPublicId ("-//pub");
    try
    {
      ScannerTestHelper.tokens (ScannerTestHelper.createScanner (new XmlParserSettings ()), aSrc);
    }
    catch (final SAXParseException ex)
    {
      assertEquals ("http://example.org/doc.xml", ex.getSystemId ());
      assertEquals ("-//pub", ex.getPublicId ());
      assertEquals (2, ex.getLineNumber ());
      return;
    }
    throw new AssertionError ("No error");
  }

  @Test
  public void testErrorInsideEntityIsReportedAtTheReference () throws Exception
  {
    // the location is the one of the document entity (internal entities have no location of their own)
    final SAXParseException ex = _error ("<!DOCTYPE a [<!ENTITY e 'x&#38;#0;'>]>\n<a>\n&e;</a>");
    assertEquals (3, ex.getLineNumber ());
  }

  @Test
  public void testDisallowDoctype () throws Exception
  {
    final XmlParserSettings aSettings = new XmlParserSettings ().setDisallowDoctype (true);
    ScannerTestHelper.parseError (aSettings, "<!DOCTYPE a><a/>");
    // documents without DOCTYPE are fine
    assertEquals (Arrays.asList ("<a>", "</a>", "EOD"), ScannerTestHelper.tokens (aSettings, "<a/>"));
  }
}
