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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.jspecify.annotations.NonNull;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXParseException;

import com.helger.xmlparser.parser.EParserFlavour;

/**
 * XInclude in both DOM flavours, compared with the JDK where it supports the case.
 *
 * @author Philip Helger
 */
public final class XIncludeDomTest
{
  private static final String XI = " xmlns:xi='http://www.w3.org/2001/XInclude'";

  @Rule
  public final TemporaryFolder m_aTmp = new TemporaryFolder ();

  @NonNull
  private File _write (@NonNull final String sName, @NonNull final String sContent) throws IOException
  {
    final File aFile = new File (m_aTmp.getRoot (), sName);
    aFile.getParentFile ().mkdirs ();
    Files.writeString (aFile.toPath (), sContent, StandardCharsets.UTF_8);
    return aFile;
  }

  @NonNull
  private static Document _parse (@NonNull final DocumentBuilderFactory aDBF, @NonNull final File aFile) throws Exception
  {
    aDBF.setNamespaceAware (true);
    aDBF.setXIncludeAware (true);
    return aDBF.newDocumentBuilder ().parse (aFile);
  }

  @NonNull
  private static Document _parse (@NonNull final EParserFlavour eFlavour, @NonNull final File aFile) throws Exception
  {
    return _parse (new PhXmlDocumentBuilderFactory (eFlavour), aFile);
  }

  private void _writeFiles () throws IOException
  {
    _write ("sub/inc.xml",
            "<?xml version='1.0'?>\n" +
                           "<!DOCTYPE r [ <!ATTLIST e id ID #IMPLIED> ]>\n" +
                           "<!-- top -->\n" +
                           "<r xml:lang='de'><e id='a1'>A1</e><f><g/></f></r>");
    _write ("t.txt", "text <&>");
  }

  @Test
  public void testSameAsJdk () throws Exception
  {
    _writeFiles ();
    for (final String sMain : new String [] { "<doc" + XI + "><xi:include href='sub/inc.xml'/></doc>",
                                              "<doc" + XI + " xml:lang='en'><xi:include href='sub/inc.xml' xpointer='element(/1/2)'/></doc>",
                                              "<doc" + XI + "><xi:include href='sub/inc.xml' xpointer='a1'/></doc>",
                                              "<doc" + XI + "><p>a<xi:include href='t.txt' parse='text'/>b</p></doc>",
                                              "<doc" + XI + "><xi:include href='nope.xml'><xi:fallback><b>FB</b></xi:fallback></xi:include></doc>" })
    {
      final File aMain = _write ("main.xml", sMain);
      final Document aJdk = _parse (DocumentBuilderFactory.newDefaultInstance (), aMain);
      for (final EParserFlavour eFlavour : EParserFlavour.values ())
      {
        final Document aDoc = _parse (eFlavour, aMain);
        assertTrue (eFlavour + ": " + sMain, aDoc.getDocumentElement ().isEqualNode (aJdk.getDocumentElement ()));
      }
    }
  }

  @Test
  public void testBaseURIAndID () throws Exception
  {
    _writeFiles ();
    final File aMain = _write ("main.xml", "<doc" + XI + "><xi:include href='sub/inc.xml'/><after/></doc>");
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
    {
      final Document aDoc = _parse (eFlavour, aMain);
      final Element aRoot = aDoc.getDocumentElement ();
      // the DOCTYPE of the included document is not part of the result
      assertNull (aDoc.getDoctype ());
      final Node aComment = aRoot.getFirstChild ();
      assertEquals (Node.COMMENT_NODE, aComment.getNodeType ());
      final Element aR = (Element) aComment.getNextSibling ();
      assertEquals ("r", aR.getTagName ());
      assertEquals ("sub/inc.xml", aR.getAttributeNS (XMLConstants.XML_NS_URI, "base"));
      if (eFlavour == EParserFlavour.FAST)
        _assertBaseURIs (aR);
      // the ID of the DTD of the included document
      final Element aE = aDoc.getElementById ("a1");
      assertNotNull (eFlavour.name (), aE);
      assertEquals ("A1", aE.getTextContent ());
    }
  }

  private void _assertBaseURIs (@NonNull final Element aR)
  {
    final String sDir = m_aTmp.getRoot ().toURI ().toString ();
    assertEquals (sDir + "sub/inc.xml", aR.getBaseURI ());
    assertEquals (sDir + "sub/inc.xml", aR.getFirstChild ().getBaseURI ());
    assertEquals (sDir + "main.xml", aR.getNextSibling ().getBaseURI ());
  }

  @Test
  public void testBaseURICompact () throws Exception
  {
    _writeFiles ();
    final File aMain = _write ("main.xml", "<doc" + XI + "><xi:include href='sub/inc.xml'/><after/></doc>");
    final Document aDoc = _parse (EParserFlavour.COMPACT, aMain);
    _assertBaseURIs ((Element) aDoc.getDocumentElement ().getFirstChild ().getNextSibling ());
  }

  @Test
  public void testNamespaceDeclarations () throws Exception
  {
    _write ("ns.xml", "<p:r xmlns:p='urn:p' xmlns='urn:d'><p:e><x/></p:e></p:r>");
    final File aMain = _write ("main.xml", "<doc" + XI + " xmlns:p='urn:other'><xi:include href='ns.xml' xpointer='element(/1/1)'/></doc>");
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
    {
      final Document aDoc = _parse (eFlavour, aMain);
      final Element aE = (Element) aDoc.getDocumentElement ().getFirstChild ();
      assertEquals ("urn:p", aE.getNamespaceURI ());
      // the declarations of the ancestors in the included document are attributes of the element
      assertEquals ("urn:p", aE.getAttributeNS (XMLConstants.XMLNS_ATTRIBUTE_NS_URI, "p"));
      assertEquals ("urn:d", aE.getAttributeNS (XMLConstants.XMLNS_ATTRIBUTE_NS_URI, "xmlns"));
      assertEquals ("urn:p", aE.lookupNamespaceURI ("p"));
      assertEquals ("urn:d", aE.getFirstChild ().getNamespaceURI ());
      assertEquals ("urn:d", aE.getFirstChild ().lookupNamespaceURI (null));
    }
  }

  @Test
  public void testNotXIncludeAware () throws Exception
  {
    _writeFiles ();
    final File aMain = _write ("main.xml", "<doc" + XI + "><xi:include href='sub/inc.xml'/></doc>");
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
    {
      final PhXmlDocumentBuilderFactory aDBF = new PhXmlDocumentBuilderFactory (eFlavour);
      aDBF.setNamespaceAware (true);
      final Document aDoc = aDBF.newDocumentBuilder ().parse (aMain);
      assertEquals ("xi:include", ((Element) aDoc.getDocumentElement ().getFirstChild ()).getTagName ());
    }
  }

  @Test
  public void testFatalError () throws Exception
  {
    final File aMain = _write ("main.xml", "<doc" + XI + "><xi:include href='nope.xml'/></doc>");
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
    {
      final PhXmlDocumentBuilderFactory aDBF = new PhXmlDocumentBuilderFactory (eFlavour);
      aDBF.setNamespaceAware (true);
      aDBF.setXIncludeAware (true);
      final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
      // quiet: the default error handler prints
      aDB.setErrorHandler (null);
      try
      {
        aDB.parse (aMain);
        fail ();
      }
      catch (final SAXParseException ex)
      {
        assertTrue (ex.getMessage (), ex.getMessage ().contains ("no xi:fallback"));
      }
    }
  }
}
