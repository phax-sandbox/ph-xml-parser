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
package com.helger.xmlparser.xinclude;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.xml.sax.Attributes;
import org.xml.sax.EntityResolver;
import org.xml.sax.InputSource;
import org.xml.sax.Locator;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.ext.DefaultHandler2;
import org.xml.sax.ext.EntityResolver2;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.sax.PhXmlXMLReader;

/**
 * XInclude through SAX: the result of the inclusion as SAX events.
 *
 * @author Philip Helger
 */
public final class XIncludeSaxTest
{
  private static final String XI = " xmlns:xi='http://www.w3.org/2001/XInclude'";

  @Rule
  public final TemporaryFolder m_aTempDir = new TemporaryFolder ();

  /** Records the events compactly; adjacent character events are merged */
  private static final class Recorder extends DefaultHandler2
  {
    private final StringBuilder m_aSB = new StringBuilder ();
    private final StringBuilder m_aText = new StringBuilder ();
    private final List <String> m_aWarnings = new ArrayList <> ();
    private final List <String> m_aLocations = new ArrayList <> ();
    private Locator m_aLocator;

    private void _flush ()
    {
      if (!m_aText.isEmpty ())
      {
        m_aSB.append ('\'').append (m_aText).append ('\'');
        m_aText.setLength (0);
      }
    }

    @Override
    public void setDocumentLocator (final Locator aLocator)
    {
      m_aLocator = aLocator;
    }

    @Override
    public void startPrefixMapping (final String sPrefix, final String sURI)
    {
      _flush ();
      m_aSB.append ("pm(").append (sPrefix).append ('=').append (sURI).append (')');
    }

    @Override
    public void endPrefixMapping (final String sPrefix)
    {
      _flush ();
      m_aSB.append ("epm(").append (sPrefix).append (')');
    }

    @Override
    public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
    {
      _flush ();
      m_aSB.append ('<').append (sQName);
      if (!sURI.isEmpty ())
        m_aSB.append ('{').append (sURI).append ('}');
      for (int i = 0; i < aAttrs.getLength (); i++)
        m_aSB.append (' ').append (aAttrs.getQName (i)).append ('=').append (aAttrs.getValue (i));
      m_aSB.append ('>');
      m_aLocations.add (sQName + "@" + m_aLocator.getSystemId () + ":" + m_aLocator.getLineNumber ());
    }

    @Override
    public void endElement (final String sURI, final String sLocalName, final String sQName)
    {
      _flush ();
      m_aSB.append ("</").append (sQName).append ('>');
    }

    @Override
    public void characters (final char [] aCh, final int nStart, final int nLength)
    {
      m_aText.append (aCh, nStart, nLength);
    }

    @Override
    public void comment (final char [] aCh, final int nStart, final int nLength)
    {
      _flush ();
      m_aSB.append ("<!--").append (aCh, nStart, nLength).append ("-->");
    }

    @Override
    public void processingInstruction (final String sTarget, final String sData)
    {
      _flush ();
      m_aSB.append ("<?").append (sTarget).append (' ').append (sData).append ("?>");
    }

    @Override
    public void warning (final SAXParseException ex)
    {
      m_aWarnings.add (ex.getMessage ());
    }

    @Override
    public void error (final SAXParseException ex) throws SAXException
    {
      throw ex;
    }

    @NonNull
    String getEvents ()
    {
      _flush ();
      return m_aSB.toString ();
    }
  }

  @NonNull
  private File _write (@NonNull final String sName, @NonNull final String sContent) throws IOException
  {
    return _write (sName, sContent, StandardCharsets.UTF_8);
  }

  @NonNull
  private File _write (@NonNull final String sName, @NonNull final String sContent, @NonNull final Charset aCharset) throws IOException
  {
    final File aFile = new File (m_aTempDir.getRoot (), sName);
    aFile.getParentFile ().mkdirs ();
    Files.writeString (aFile.toPath (), sContent, aCharset);
    return aFile;
  }

  @NonNull
  private static PhXmlXMLReader _createReader (@NonNull final EParserFlavour eFlavour, @NonNull final Recorder aRec) throws SAXException
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader (eFlavour);
    aReader.setFeature (PhXmlXMLReader.FEATURE_XINCLUDE, true);
    aReader.setContentHandler (aRec);
    aReader.setErrorHandler (aRec);
    aReader.setProperty ("http://xml.org/sax/properties/lexical-handler", aRec);
    return aReader;
  }

  @NonNull
  private static Recorder _parse (@NonNull final File aFile) throws Exception
  {
    final Recorder aRec = new Recorder ();
    _createReader (EParserFlavour.FAST, aRec).parse (aFile.toURI ().toString ());
    // both flavours give the same result
    final Recorder aRec2 = new Recorder ();
    _createReader (EParserFlavour.COMPACT, aRec2).parse (aFile.toURI ().toString ());
    assertEquals (aRec.getEvents (), aRec2.getEvents ());
    return aRec;
  }

  @NonNull
  private String _events (@NonNull final String sMain) throws Exception
  {
    return _parse (_write ("main.xml", sMain)).getEvents ();
  }

  @NonNull
  private String _fatal (@NonNull final String sMain) throws Exception
  {
    try
    {
      _events (sMain);
      fail ("Fatal error expected");
      return null;
    }
    catch (final SAXParseException ex)
    {
      return ex.getMessage ();
    }
  }

  private void _writeInc () throws IOException
  {
    _write ("inc.xml",
            "<?xml version='1.0'?>\n" +
                       "<!DOCTYPE r [ <!ATTLIST e id ID #IMPLIED> ]>\n" +
                       "<!-- top -->\n" +
                       "<?pi data?>\n" +
                       "<r xml:lang='de'><e id='a1'>A1</e><e xml:id='x2'>X2</e><f><g/></f></r>");
  }

  @Test
  public void testWholeDocument () throws Exception
  {
    _writeInc ();
    // the DOCTYPE of the included document is not part of the result, its comments and PIs are
    assertEquals ("pm(xi=http://www.w3.org/2001/XInclude)<doc>" +
                  "<!-- top --><?pi data?>" +
                  "<r xml:lang=de xml:base=inc.xml><e id=a1>'A1'</e><e xml:id=x2>'X2'</e><f><g></g></f></r>" +
                  "</doc>epm(xi)",
                  _events ("<doc" + XI + "><xi:include href='inc.xml'/></doc>"));
  }

  @Test
  public void testDisabledOrNotNamespaceAware () throws Exception
  {
    _writeInc ();
    final File aMain = _write ("main.xml", "<doc" + XI + "><xi:include href='inc.xml'/></doc>");
    final Recorder aRec = new Recorder ();
    final PhXmlXMLReader aReader = _createReader (EParserFlavour.FAST, aRec);
    aReader.setFeature (PhXmlXMLReader.FEATURE_XINCLUDE, false);
    aReader.parse (aMain.toURI ().toString ());
    assertEquals ("pm(xi=http://www.w3.org/2001/XInclude)<doc><xi:include{http://www.w3.org/2001/XInclude} href=inc.xml></xi:include></doc>epm(xi)",
                  aRec.getEvents ());

    // without namespaces nothing is included, as in the JDK
    final Recorder aRec2 = new Recorder ();
    final PhXmlXMLReader aReader2 = _createReader (EParserFlavour.FAST, aRec2);
    aReader2.setFeature ("http://xml.org/sax/features/namespaces", false);
    aReader2.parse (aMain.toURI ().toString ());
    assertEquals ("<doc xmlns:xi=http://www.w3.org/2001/XInclude><xi:include href=inc.xml></xi:include></doc>", aRec2.getEvents ());
  }

  @Test
  public void testOtherNamespaceIsNoInclude () throws Exception
  {
    _writeInc ();
    // the 2003 namespace of a draft is not XInclude 1.0
    assertEquals ("pm(xi=http://www.w3.org/2003/XInclude)<doc><xi:include{http://www.w3.org/2003/XInclude} href=inc.xml></xi:include></doc>epm(xi)",
                  _events ("<doc xmlns:xi='http://www.w3.org/2003/XInclude'><xi:include href='inc.xml'/></doc>"));
  }

  @Test
  public void testBaseURIFixup () throws Exception
  {
    _write ("sub/inc.xml", "<r/>");
    _write ("other/x.xml", "<x/>");
    assertEquals ("<doc><r xml:base=sub/inc.xml></r></doc>",
                  _events ("<doc><xi:include" + XI + " href='sub/inc.xml'/></doc>"));
    // relative to the base URI of the include parent, which xml:base changes
    assertEquals ("<doc xml:base=sub/><r xml:base=inc.xml></r></doc>",
                  _events ("<doc xml:base='sub/'><xi:include" + XI + " href='inc.xml'/></doc>"));
    assertEquals ("<doc xml:base=sub/><x xml:base=../other/x.xml></x></doc>",
                  _events ("<doc xml:base='sub/'><xi:include" + XI + " href='../other/x.xml'/></doc>"));
    // an xml:base of the xi:include element only changes how href is resolved
    assertEquals ("<doc><r xml:base=sub/inc.xml></r></doc>",
                  _events ("<doc><xi:include" + XI + " xml:base='sub/' href='inc.xml'/></doc>"));
  }

  @Test
  public void testBaseURIFixupReplacesOwnXmlBase () throws Exception
  {
    _write ("sub/inc.xml", "<r xml:base='deeper/'><s/></r>");
    assertEquals ("<doc><r xml:base=sub/deeper/><s></s></r></doc>",
                  _events ("<doc><xi:include" + XI + " href='sub/inc.xml'/></doc>"));
  }

  @Test
  public void testFixupsOff () throws Exception
  {
    _write ("sub/inc.xml", "<r xml:lang='de'><e/></r>");
    final File aMain = _write ("main.xml", "<doc xml:lang='en'><xi:include" + XI + " href='sub/inc.xml' xpointer='element(/1/1)'/></doc>");
    final Recorder aRec = new Recorder ();
    final PhXmlXMLReader aReader = _createReader (EParserFlavour.FAST, aRec);
    aReader.setFeature (PhXmlXMLReader.FEATURE_XINCLUDE_FIXUP_BASE_URIS, false);
    aReader.setFeature (PhXmlXMLReader.FEATURE_XINCLUDE_FIXUP_LANGUAGE, false);
    assertFalse (aReader.getFeature (PhXmlXMLReader.FEATURE_XINCLUDE_FIXUP_BASE_URIS));
    aReader.parse (aMain.toURI ().toString ());
    assertEquals ("<doc xml:lang=en><e></e></doc>", aRec.getEvents ());
  }

  @Test
  public void testLanguageFixup () throws Exception
  {
    _write ("inc.xml", "<r xml:lang='de'><e/><n xml:lang='EN'/></r><!-- -->");
    _write ("nolang.xml", "<r/>");
    // the language of the included element differs from the include parent
    assertEquals ("<doc xml:lang=en><e xml:base=inc.xml xml:lang=de></e></doc>",
                  _events ("<doc xml:lang='en'><xi:include" + XI + " href='inc.xml' xpointer='element(/1/1)'/></doc>"));
    // no language in the included document: xml:lang="" undeclares the inherited one
    assertEquals ("<doc xml:lang=en><r xml:base=nolang.xml xml:lang=></r></doc>",
                  _events ("<doc xml:lang='en'><xi:include" + XI + " href='nolang.xml'/></doc>"));
    // the same language (case is ignored): no fix-up; an own xml:lang stays as it is
    assertEquals ("<doc xml:lang=DE><e xml:base=inc.xml></e></doc>",
                  _events ("<doc xml:lang='DE'><xi:include" + XI + " href='inc.xml' xpointer='element(/1/1)'/></doc>"));
    assertEquals ("<doc><n xml:lang=EN xml:base=inc.xml></n></doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='element(/1/2)'/></doc>"));
  }

  @Test
  public void testXPointerShorthand () throws Exception
  {
    _writeInc ();
    // an ID declared in the DTD of the included document
    assertEquals ("<doc><e id=a1 xml:base=inc.xml xml:lang=de>'A1'</e></doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='a1'/></doc>"));
    // xml:id is an ID without a DTD (the JDK does not support this)
    assertEquals ("<doc><e xml:id=x2 xml:base=inc.xml xml:lang=de>'X2'</e></doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='x2'/></doc>"));
  }

  @Test
  public void testXPointerElementScheme () throws Exception
  {
    _writeInc ();
    assertEquals ("<doc><f xml:base=inc.xml xml:lang=de><g></g></f></doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='element(/1/3)'/></doc>"));
    assertEquals ("<doc><g xml:base=inc.xml xml:lang=de></g></doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='element(/1/3/1)'/></doc>"));
    assertEquals ("<doc><e id=a1 xml:base=inc.xml xml:lang=de>'A1'</e></doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='element(a1)'/></doc>"));
    _write ("ids.xml", "<r><p xml:id='p'><a/><b><c/></b></p><q/></r>");
    assertEquals ("<doc><c xml:base=ids.xml></c></doc>",
                  _events ("<doc><xi:include" + XI + " href='ids.xml' xpointer='element(p/2/1)'/></doc>"));
  }

  @Test
  public void testXPointerParts () throws Exception
  {
    _writeInc ();
    // the first part that identifies an element wins; unknown schemes are skipped with a warning
    final Recorder aRec = _parse (_write ("main.xml",
                                          "<doc><xi:include" +
                                                      XI +
                                                      " href='inc.xml' xpointer='foo(bar) element(nope) xmlns(x=urn:x) element(/1/2)'/></doc>"));
    assertEquals ("<doc><e xml:id=x2 xml:base=inc.xml xml:lang=de>'X2'</e></doc>", aRec.getEvents ());
    assertEquals (1, aRec.m_aWarnings.size ());
    assertTrue (aRec.m_aWarnings.get (0), aRec.m_aWarnings.get (0).contains ("'foo'"));
    // escaped parentheses in the scheme data
    assertEquals ("<doc>'FB'</doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='foo(a^(b^)c^^) element(nope)'><xi:fallback>FB</xi:fallback></xi:include></doc>"));
  }

  @Test
  public void testXPointerResourceErrors () throws Exception
  {
    _writeInc ();
    // the xpointer() scheme is not supported: no part identifies anything, so the fallback is used
    final Recorder aRec = _parse (_write ("main.xml",
                                          "<doc><xi:include" +
                                                      XI +
                                                      " href='inc.xml' xpointer='xpointer(/r)'><xi:fallback><fb/></xi:fallback></xi:include></doc>"));
    assertEquals ("<doc><fb></fb></doc>", aRec.getEvents ());
    assertEquals (2, aRec.m_aWarnings.size ());
    assertTrue (aRec.m_aWarnings.get (0), aRec.m_aWarnings.get (0).contains ("'xpointer' is not supported"));
    // nothing identified
    assertEquals ("<doc>'FB'</doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='zzz'><xi:fallback>FB</xi:fallback></xi:include></doc>"));
    assertEquals ("<doc>'FB'</doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='element(/2)'><xi:fallback>FB</xi:fallback></xi:include></doc>"));
    // element(a1/1): the element with the ID has no element child
    assertEquals ("<doc>'FB'</doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='element(a1/1)'><xi:fallback>FB</xi:fallback></xi:include></doc>"));
    // syntax errors
    for (final String sBad : new String [] { "element(/1", "a b", "element(/1)x", "foo(^x)", "(x)" })
      assertEquals (sBad,
                    "<doc>'FB'</doc>",
                    _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='" + sBad + "'><xi:fallback>FB</xi:fallback></xi:include></doc>"));
    // without fallback a resource error is fatal
    final String sMsg = _fatal ("<doc><xi:include" + XI + " href='inc.xml' xpointer='zzz'/></doc>");
    assertTrue (sMsg, sMsg.contains ("no xi:fallback"));
  }

  @Test
  public void testText () throws Exception
  {
    _write ("t.txt", "plain <text> & more\r\nline 2\n");
    // no markup, and line ends are taken as they are
    assertEquals ("<doc>'plain <text> & more\r\nline 2\n'</doc>",
                  _events ("<doc><xi:include" + XI + " href='t.txt' parse='text'/></doc>"));
    _write ("latin1.txt", "grüß", StandardCharsets.ISO_8859_1);
    assertEquals ("<doc>'grüß'</doc>",
                  _events ("<doc><xi:include" + XI + " href='latin1.txt' parse='text' encoding='ISO-8859-1'/></doc>"));
    // the byte order mark is not part of the text
    _write ("bom.txt", "﻿bom");
    assertEquals ("<doc>'bom'</doc>", _events ("<doc><xi:include" + XI + " href='bom.txt' parse='text'/></doc>"));
    // empty text gives no event
    _write ("empty.txt", "");
    assertEquals ("<doc></doc>", _events ("<doc><xi:include" + XI + " href='empty.txt' parse='text'/></doc>"));
  }

  @Test
  public void testTextErrors () throws Exception
  {
    _write ("t.txt", "a\u0001b");
    String sMsg = _fatal ("<doc><xi:include" + XI + " href='t.txt' parse='text'/></doc>");
    assertTrue (sMsg, sMsg.contains ("U+1"));
    // malformed bytes for the encoding are a resource error
    _write ("bad.txt", "grüß", StandardCharsets.ISO_8859_1);
    assertEquals ("<doc>'FB'</doc>",
                  _events ("<doc><xi:include" + XI + " href='bad.txt' parse='text'><xi:fallback>FB</xi:fallback></xi:include></doc>"));
    // an unknown encoding too
    assertEquals ("<doc>'FB'</doc>",
                  _events ("<doc><xi:include" + XI + " href='t.txt' parse='text' encoding='no-such'><xi:fallback>FB</xi:fallback></xi:include></doc>"));
    sMsg = _fatal ("<doc><xi:include" + XI + " href='t.txt' parse='text' xpointer='a'/></doc>");
    assertTrue (sMsg, sMsg.contains ("must not have an 'xpointer'"));
  }

  @Test
  public void testFallback () throws Exception
  {
    _write ("t.txt", "text");
    // other children of xi:include are ignored; the fallback content is processed, includes too
    final Recorder aRec = _parse (_write ("main.xml",
                                          "<doc><xi:include" +
                                                      XI +
                                                      " href='nope.xml'><!--c-->x<ignored><xi:other/></ignored><xi:fallback><b>FB</b><xi:include href='t.txt' parse='text'/></xi:fallback></xi:include></doc>"));
    assertEquals ("<doc><b>'FB'</b>'text'</doc>", aRec.getEvents ());
    assertEquals (1, aRec.m_aWarnings.size ());
    assertTrue (aRec.m_aWarnings.get (0), aRec.m_aWarnings.get (0).contains ("nope.xml"));
    // a nested fallback
    assertEquals ("<doc>'inner'</doc>",
                  _events ("<doc><xi:include" +
                           XI +
                           " href='nope.xml'><xi:fallback><xi:include href='nope2.xml'><xi:fallback>inner</xi:fallback></xi:include></xi:fallback></xi:include></doc>"));
    // the fallback is not used if the resource is there
    _write ("inc.xml", "<r/>");
    assertEquals ("<doc><r xml:base=inc.xml></r></doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml'><xi:fallback>FB</xi:fallback></xi:include></doc>"));
    // an empty fallback gives nothing
    assertEquals ("<doc></doc>", _events ("<doc><xi:include" + XI + " href='nope.xml'><xi:fallback/></xi:include></doc>"));
  }

  @Test
  public void testFatalErrors () throws Exception
  {
    _write ("inc.xml", "<r/>");
    _write ("bad.xml", "<bad><x></bad>");
    String sMsg = _fatal ("<doc><xi:include" + XI + " href='nope.xml'/></doc>");
    assertTrue (sMsg, sMsg.contains ("no xi:fallback"));
    sMsg = _fatal ("<doc><xi:include" + XI + " href='inc.xml#x'/></doc>");
    assertTrue (sMsg, sMsg.contains ("fragment identifier"));
    sMsg = _fatal ("<doc><xi:include" + XI + "/></doc>");
    assertTrue (sMsg, sMsg.contains ("'xpointer'"));
    sMsg = _fatal ("<doc><xi:include" + XI + " href=''/></doc>");
    assertTrue (sMsg, sMsg.contains ("'xpointer'"));
    sMsg = _fatal ("<doc><xi:include" + XI + " href='inc.xml' parse='foo'/></doc>");
    assertTrue (sMsg, sMsg.contains ("'parse'"));
    sMsg = _fatal ("<doc><xi:include" + XI + " href='nope.xml'><xi:fallback/><xi:fallback/></xi:include></doc>");
    assertTrue (sMsg, sMsg.contains ("more than one xi:fallback"));
    // also when the fallback is not used
    sMsg = _fatal ("<doc><xi:include" + XI + " href='inc.xml'><xi:fallback/><xi:fallback/></xi:include></doc>");
    assertTrue (sMsg, sMsg.contains ("more than one xi:fallback"));
    sMsg = _fatal ("<doc><xi:include" + XI + " href='inc.xml'><xi:include href='inc.xml'/></xi:include></doc>");
    assertTrue (sMsg, sMsg.contains ("xi:include must not be a child"));
    sMsg = _fatal ("<doc" + XI + "><xi:fallback/></doc>");
    assertTrue (sMsg, sMsg.contains ("must be a child of xi:include"));
    sMsg = _fatal ("<doc><xi:include" + XI + " href='inc.xml' accept='a&#x0A;b'/></doc>");
    assertTrue (sMsg, sMsg.contains ("'accept'"));
    sMsg = _fatal ("<doc><xi:include" + XI + " href='inc.xml' accept-language='d&#xE9;'/></doc>");
    assertTrue (sMsg, sMsg.contains ("'accept-language'"));
    // the included document must be well-formed: a fatal error, not a resource error
    try
    {
      _events ("<doc><xi:include" + XI + " href='bad.xml'><xi:fallback/></xi:include></doc>");
      fail ();
    }
    catch (final SAXParseException ex)
    {
      assertTrue (ex.getSystemId (), ex.getSystemId ().endsWith ("bad.xml"));
    }
  }

  @Test
  public void testInclusionLoop () throws Exception
  {
    _write ("a.xml", "<a><xi:include" + XI + " href='b.xml'/></a>");
    _write ("b.xml", "<b><xi:include" + XI + " href='a.xml'/></b>");
    String sMsg = _fatal ("<doc><xi:include" + XI + " href='a.xml'/></doc>");
    assertTrue (sMsg, sMsg.contains ("Inclusion loop"));
    // the document itself
    sMsg = _fatal ("<doc><xi:include" + XI + " href='main.xml'/></doc>");
    assertTrue (sMsg, sMsg.contains ("Inclusion loop"));
    // an element of the document that contains the include, by xpointer
    sMsg = _fatal ("<doc xml:id='d'><xi:include" + XI + " xpointer='d'/></doc>");
    assertTrue (sMsg, sMsg.contains ("Inclusion loop"));
  }

  @Test
  public void testSameDocument () throws Exception
  {
    // the document is read again from its system ID; no fix-up, the base URI is the same
    assertEquals ("<doc><p xml:id=q>'Q'</p><p xml:id=q>'Q'</p></doc>",
                  _events ("<doc><p xml:id='q'>Q</p><xi:include" + XI + " xpointer='q'/></doc>"));
    assertEquals ("<doc><p xml:id=q>'Q'</p><p xml:id=q>'Q'</p></doc>",
                  _events ("<doc><p xml:id='q'>Q</p><xi:include" + XI + " href='' xpointer='element(/1/1)'/></doc>"));
  }

  @Test
  public void testSameDocumentWithoutSystemID () throws Exception
  {
    final Recorder aRec = new Recorder ();
    final PhXmlXMLReader aReader = _createReader (EParserFlavour.FAST, aRec);
    aReader.parse (new InputSource (new NonBlockingStringReader ("<doc><p xml:id='q'/><xi:include" +
                                                                 XI +
                                                                 " xpointer='q'><xi:fallback>FB</xi:fallback></xi:include></doc>")));
    assertEquals ("<doc><p xml:id=q></p>'FB'</doc>", aRec.getEvents ());
  }

  @Test
  public void testNested () throws Exception
  {
    // relative references of an included document are resolved against its own location
    _write ("sub/a.xml", "<a><xi:include" + XI + " href='deeper/b.xml'/><xi:include" + XI + " href='t.txt' parse='text'/></a>");
    _write ("sub/deeper/b.xml", "<b/>");
    _write ("sub/t.txt", "T");
    assertEquals ("<doc><a xml:base=sub/a.xml><b xml:base=deeper/b.xml></b>'T'</a></doc>",
                  _events ("<doc><xi:include" + XI + " href='sub/a.xml'/></doc>"));
  }

  @Test
  public void testXPointerOnAcquiredInfoset () throws Exception
  {
    // XInclude 4.2: for another document the xpointer sees the acquired infoset, the document with
    // its own inclusions done
    _write ("a.xml", "<a xml:id='x'>A</a>");
    _write ("inc.xml", "<r><xi:include" + XI + " href='a.xml'/><s xml:id='s'>S</s></r>");
    assertEquals ("<doc><a xml:id=x xml:base=a.xml>'A'</a></doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='element(/1/1)'/></doc>"));
    assertEquals ("<doc><s xml:id=s xml:base=inc.xml>'S'</s></doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='element(/1/2)'/></doc>"));
    // an ID of a document the included document includes
    assertEquals ("<doc><a xml:id=x xml:base=a.xml>'A'</a></doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='x'/></doc>"));
    // so a missing resource outside of the selected element is a fatal error too
    _write ("inc2.xml", "<r><xi:include" + XI + " href='nope.xml'/><s xml:id='s'>S</s></r>");
    final String sMsg = _fatal ("<doc><xi:include" + XI + " href='inc2.xml' xpointer='s'/></doc>");
    assertTrue (sMsg, sMsg.contains ("no xi:fallback"));
  }

  @Test
  public void testXPointerOnSourceInfoset () throws Exception
  {
    // an intra-document reference sees the source infoset; a selected xi:include is processed
    assertEquals ("<doc><p>'P'</p><p>'P'</p><p>'P'</p></doc>",
                  _events ("<doc><xi:include" +
                           XI +
                           " xpointer='element(/1/3)'/><xi:include" +
                           XI +
                           " xpointer='element(/1/1)'/><p>P</p></doc>"));
    // an xi:include that selects itself is an inclusion loop
    final String sMsg = _fatal ("<doc><xi:include" + XI + " xpointer='element(/1/1)'/></doc>");
    assertTrue (sMsg, sMsg.contains ("Inclusion loop"));
  }

  @Test
  public void testLanguageEmptyIsNoLanguage () throws Exception
  {
    // xml:lang="" results in no language (XInclude 4.5.6): no fix-up below a parent without one
    _write ("inc.xml", "<r xml:lang=''><s xml:id='s'>S</s></r>");
    assertEquals ("<doc><s xml:id=s xml:base=inc.xml>'S'</s></doc>",
                  _events ("<doc><xi:include" + XI + " href='inc.xml' xpointer='s'/></doc>"));
    assertEquals ("<doc xml:lang=en><s xml:id=s xml:base=inc.xml xml:lang=>'S'</s></doc>",
                  _events ("<doc xml:lang='en'><xi:include" + XI + " href='inc.xml' xpointer='s'/></doc>"));
  }

  @Test
  public void testTextByteOrderMark () throws Exception
  {
    final byte [] aLE = { (byte) 0xFF, (byte) 0xFE, 'T', 0 };
    Files.write (new File (m_aTempDir.getRoot (), "le.txt").toPath (), aLE);
    // XInclude 4.3: a byte order mark in UTF-16, but a character in UTF-16LE
    assertEquals ("<doc>'T'</doc>",
                  _events ("<doc><xi:include" + XI + " href='le.txt' parse='text' encoding='UTF-16'/></doc>"));
    assertEquals ("<doc>'\uFEFFT'</doc>",
                  _events ("<doc><xi:include" + XI + " href='le.txt' parse='text' encoding='UTF-16LE'/></doc>"));
    _write ("u8.txt", "\uFEFFT");
    assertEquals ("<doc>'T'</doc>", _events ("<doc><xi:include" + XI + " href='u8.txt' parse='text'/></doc>"));
  }

  @Test
  public void testInvalidHref () throws Exception
  {
    // XInclude 3.1: a syntactically invalid URI is a fatal error, not a resource error
    for (final String sHref : new String [] { "a%5.xml", "a%.xml", "a%zz.xml", "a%4" })
    {
      final String sMsg = _fatal ("<doc><xi:include" + XI + " href='" + sHref + "'><xi:fallback>FB</xi:fallback></xi:include></doc>");
      assertTrue (sMsg, sMsg.contains ("not a syntactically valid URI reference"));
    }
  }

  @Test
  public void testNamespaces () throws Exception
  {
    _write ("ns.xml", "<p:r xmlns:p='urn:p' xmlns:q='urn:q'><p:e q:a='1'/><x/></p:r>");
    // the prefixes declared on ancestors that are not included are declared on the top element
    assertEquals ("<doc>pm(p=urn:p)pm(q=urn:q)<p:e{urn:p} q:a=1 xml:base=ns.xml></p:e>epm(p)epm(q)</doc>",
                  _events ("<doc><xi:include" + XI + " href='ns.xml' xpointer='element(/1/1)'/></doc>"));
    // a binding the include parent already has is not repeated
    assertEquals ("pm(q=urn:q)<doc>pm(p=urn:p)<p:e{urn:p} q:a=1 xml:base=ns.xml></p:e>epm(p)</doc>epm(q)",
                  _events ("<doc xmlns:q='urn:q'><xi:include" + XI + " href='ns.xml' xpointer='element(/1/1)'/></doc>"));
    // an element in no namespace below an include parent with a default namespace undeclares it
    assertEquals ("pm(=urn:d)<doc{urn:d}>pm(p=urn:p)pm(q=urn:q)pm(=)<x xml:base=ns.xml></x>epm(p)epm(q)epm()</doc>epm()",
                  _events ("<doc xmlns='urn:d'><xi:include" + XI + " href='ns.xml' xpointer='element(/1/2)'/></doc>"));
  }

  @Test
  public void testDocumentElementIsInclude () throws Exception
  {
    _writeInc ();
    // the included document element is the document element of the result
    assertEquals ("<e id=a1 xml:base=inc.xml xml:lang=de>'A1'</e>",
                  _events ("<?xml version='1.0'?><xi:include" + XI + " href='inc.xml' xpointer='a1'/>"));
    assertEquals ("<!-- top --><?pi data?><r xml:lang=de xml:base=inc.xml><e id=a1>'A1'</e><e xml:id=x2>'X2'</e><f><g></g></f></r>",
                  _events ("<xi:include" + XI + " href='inc.xml'/>"));
    _write ("t.txt", "T");
    String sMsg = _fatal ("<xi:include" + XI + " href='t.txt' parse='text'/>");
    assertTrue (sMsg, sMsg.contains ("document level"));
    sMsg = _fatal ("<xi:include" + XI + " href='nope.xml'><xi:fallback><a/><b/></xi:fallback></xi:include>");
    assertTrue (sMsg, sMsg.contains ("more than one document element"));
    sMsg = _fatal ("<xi:include" + XI + " href='nope.xml'><xi:fallback>text</xi:fallback></xi:include>");
    assertTrue (sMsg, sMsg.contains ("document level"));
    sMsg = _fatal ("<xi:include" + XI + " href='nope.xml'><xi:fallback/></xi:include>");
    assertTrue (sMsg, sMsg.contains ("no document element"));
    // white space around the fallback element is dropped
    assertEquals ("<a></a>", _events ("<xi:include" + XI + " href='nope.xml'><xi:fallback>\n <a/>\n</xi:fallback></xi:include>"));
  }

  @Test
  public void testLocator () throws Exception
  {
    _write ("inc.xml", "<r>\n\n<e/></r>");
    final Recorder aRec = _parse (_write ("main.xml", "<doc>\n<xi:include" + XI + " href='inc.xml'/>\n<after/></doc>"));
    final String sDir = m_aTempDir.getRoot ().toURI ().toString ();
    assertEquals ("[doc@" + sDir + "main.xml:1, r@" + sDir + "inc.xml:1, e@" + sDir + "inc.xml:3, after@" + sDir + "main.xml:3]",
                  aRec.m_aLocations.toString ());
  }

  @Test
  public void testEntityResolver () throws Exception
  {
    final File aMain = _write ("main.xml",
                               "<doc><xi:include" +
                                           XI +
                                           " href='virtual.xml'/><xi:include" +
                                           XI +
                                           " href='virtual.txt' parse='text'/></doc>");
    final List <String> aCalls = new ArrayList <> ();
    final Recorder aRec = new Recorder ();
    final PhXmlXMLReader aReader = _createReader (EParserFlavour.FAST, aRec);
    aReader.setEntityResolver (new EntityResolver2 ()
    {
      public InputSource getExternalSubset (final String sName, final String sBaseURI)
      {
        return null;
      }

      public InputSource resolveEntity (final String sPublicID, final String sSystemID)
      {
        throw new UnsupportedOperationException ();
      }

      public InputSource resolveEntity (@Nullable final String sName,
                                        @Nullable final String sPublicID,
                                        final String sBaseURI,
                                        final String sSystemID)
      {
        // like the JDK: no name and no public ID, the href as written and the base URI
        aCalls.add (sName + "|" + sPublicID + "|" + sBaseURI.equals (aMain.toURI ().toString ()) + "|" + sSystemID);
        return new InputSource (new NonBlockingStringReader (sSystemID.endsWith (".xml") ? "<v/>" : "virtual text"));
      }
    });
    aReader.parse (aMain.toURI ().toString ());
    // the input source of the resolver has the resolved location as system ID
    assertEquals ("<doc><v xml:base=virtual.xml></v>'virtual text'</doc>", aRec.getEvents ());
    assertEquals ("[null|null|true|virtual.xml, null|null|true|virtual.txt]", aCalls.toString ());
  }

  @NonNull
  private static Recorder _parseWithAccess (@NonNull final EParserFlavour eFlavour,
                                            @NonNull final File aMain,
                                            @NonNull final String sAccess,
                                            @Nullable final EntityResolver aResolver) throws Exception
  {
    final Recorder aRec = new Recorder ();
    final PhXmlXMLReader aReader = _createReader (eFlavour, aRec);
    aReader.setProperty (XMLConstants.ACCESS_EXTERNAL_DTD, sAccess);
    if (aResolver != null)
      aReader.setEntityResolver (aResolver);
    aReader.parse (aMain.toURI ().toString ());
    return aRec;
  }

  @Test
  public void testAccessExternalDtd () throws Exception
  {
    _writeInc ();
    _write ("t.txt", "text");
    final File aMain = _write ("main.xml", "<doc" + XI + "><xi:include href='t.txt' parse='text'/></doc>");
    final File aMainFB = _write ("fb.xml",
                                 "<doc" +
                                           XI +
                                           "><xi:include href='inc.xml'><xi:fallback>FB1</xi:fallback></xi:include>" +
                                           "<xi:include href='t.txt' parse='text'><xi:fallback>FB2</xi:fallback></xi:include></doc>");
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
    {
      // allowed protocol
      assertEquals ("pm(xi=http://www.w3.org/2001/XInclude)<doc>'text'</doc>epm(xi)",
                    _parseWithAccess (eFlavour, aMain, "file", null).getEvents ());
      assertEquals ("pm(xi=http://www.w3.org/2001/XInclude)<doc>'text'</doc>epm(xi)",
                    _parseWithAccess (eFlavour, aMain, "http, file", null).getEvents ());

      // denied protocol: a resource error, so the fallback is used (unlike the JDK, which does not
      // restrict XInclude)
      for (final String sAccess : new String [] { "", "http", "jar,https" })
      {
        final Recorder aRec = _parseWithAccess (eFlavour, aMainFB, sAccess, null);
        assertEquals ("pm(xi=http://www.w3.org/2001/XInclude)<doc>'FB1FB2'</doc>epm(xi)", aRec.getEvents ());
        assertTrue (aRec.m_aWarnings.toString (), aRec.m_aWarnings.toString ().contains ("accessExternalDTD"));
      }

      // denied protocol without fallback: fatal, naming the property
      try
      {
        _parseWithAccess (eFlavour, aMain, "http", null);
        fail ("Fatal error expected");
      }
      catch (final SAXParseException ex)
      {
        assertTrue (ex.getMessage (), ex.getMessage ().contains ("no xi:fallback"));
        assertTrue (ex.getMessage (), ex.getMessage ().contains ("accessExternalDTD"));
      }

      // what the resolver supplies is not restricted: a stream, and a system ID the parser opens
      final String sTextURI = new File (m_aTempDir.getRoot (), "t.txt").toURI ().toString ();
      assertEquals ("pm(xi=http://www.w3.org/2001/XInclude)<doc>'resolved'</doc>epm(xi)",
                    _parseWithAccess (eFlavour,
                                      aMain,
                                      "",
                                      (sPublicID, sSystemID) -> new InputSource (new NonBlockingStringReader ("resolved"))).getEvents ());
      assertEquals ("pm(xi=http://www.w3.org/2001/XInclude)<doc>'text'</doc>epm(xi)",
                    _parseWithAccess (eFlavour, aMain, "", (sPublicID, sSystemID) -> new InputSource (sTextURI)).getEvents ());
      // a resolver that supplies nothing does not lift the restriction
      assertEquals ("pm(xi=http://www.w3.org/2001/XInclude)<doc>'FB1FB2'</doc>epm(xi)",
                    _parseWithAccess (eFlavour, aMainFB, "", (sPublicID, sSystemID) -> null).getEvents ());
      // an empty input source of the resolver stays a resource error, as for entities
      assertEquals ("pm(xi=http://www.w3.org/2001/XInclude)<doc>'FB1FB2'</doc>epm(xi)",
                    _parseWithAccess (eFlavour, aMainFB, "all", (sPublicID, sSystemID) -> new InputSource ()).getEvents ());
    }
  }

  @Test
  public void testReaderReuse () throws Exception
  {
    _writeInc ();
    final File aMain = _write ("main.xml", "<doc><xi:include" + XI + " href='inc.xml' xpointer='a1'/></doc>");
    final File aBad = _write ("bad.xml", "<doc><xi:include" + XI + " href='nope.xml'/></doc>");
    final Recorder aRec = new Recorder ();
    final PhXmlXMLReader aReader = _createReader (EParserFlavour.COMPACT, aRec);
    try
    {
      aReader.parse (aBad.toURI ().toString ());
      fail ();
    }
    catch (final SAXParseException ex)
    {
      // expected
    }
    for (int i = 0; i < 3; i++)
    {
      final Recorder aRec2 = new Recorder ();
      aReader.setContentHandler (aRec2);
      aReader.parse (aMain.toURI ().toString ());
      assertEquals ("<doc><e id=a1 xml:base=inc.xml xml:lang=de>'A1'</e></doc>", aRec2.getEvents ());
    }
  }

  @Test
  public void testValidating () throws Exception
  {
    // each document is validated against its own DTD before inclusion, as Xerces does
    _write ("inc.xml", "<!DOCTYPE r [<!ELEMENT r (#PCDATA)>]><r>x</r>");
    final File aMain = _write ("main.xml",
                               "<!DOCTYPE doc [<!ELEMENT doc (xi:include)><!ELEMENT xi:include EMPTY>" +
                                           "<!ATTLIST xi:include xmlns:xi CDATA #FIXED 'http://www.w3.org/2001/XInclude' href CDATA #REQUIRED>]>" +
                                           "<doc><xi:include href='inc.xml'/></doc>");
    final Recorder aRec = new Recorder ();
    final PhXmlXMLReader aReader = _createReader (EParserFlavour.FAST, aRec);
    aReader.setFeature ("http://xml.org/sax/features/validation", true);
    aReader.parse (aMain.toURI ().toString ());
    // the namespace declaration is one of the xi:include element, which is not part of the result
    assertEquals ("<doc><r xml:base=inc.xml>'x'</r></doc>", aRec.getEvents ());
    // an invalid included document
    _write ("inc.xml", "<!DOCTYPE r [<!ELEMENT r EMPTY>]><r>x</r>");
    try
    {
      aReader.parse (aMain.toURI ().toString ());
      fail ();
    }
    catch (final SAXParseException ex)
    {
      assertTrue (ex.getSystemId (), ex.getSystemId ().endsWith ("inc.xml"));
    }
  }
}
