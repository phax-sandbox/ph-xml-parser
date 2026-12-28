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
package com.helger.xmlparser.sax;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.jspecify.annotations.NonNull;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.xml.sax.Attributes;
import org.xml.sax.EntityResolver;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link SchemaValidatingXMLReader}: XML Schema validation while parsing.
 *
 * @author Philip Helger
 */
public final class SchemaValidatingXMLReaderTest
{
  private static final String XSD = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema' targetNamespace='urn:t' xmlns='urn:t' elementFormDefault='qualified'>" +
                                    "<xs:element name='root'><xs:complexType><xs:sequence>" +
                                    "<xs:element name='n' type='xs:int' maxOccurs='unbounded'/>" +
                                    "</xs:sequence><xs:attribute name='a' type='xs:string' default='dflt'/></xs:complexType></xs:element>" +
                                    "</xs:schema>";

  @Rule
  public final TemporaryFolder m_aTmp = new TemporaryFolder ();

  /** Records events and errors */
  private static final class Recorder extends DefaultHandler2
  {
    private final List <String> m_aEvents = new ArrayList <> ();
    private final List <SAXParseException> m_aWarnings = new ArrayList <> ();
    private final List <SAXParseException> m_aErrors = new ArrayList <> ();
    private final List <SAXParseException> m_aFatalErrors = new ArrayList <> ();
    // the exception that ended the parse, if any
    private SAXParseException m_aThrown;

    @Override
    public void startPrefixMapping (final String sPrefix, final String sURI)
    {
      m_aEvents.add ("xmlns:" + sPrefix + "=" + sURI);
    }

    @Override
    public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
    {
      final StringBuilder aSB = new StringBuilder ("<{").append (sURI).append ('}').append (sLocalName);
      for (int i = 0; i < aAttrs.getLength (); i++)
        aSB.append (' ').append (aAttrs.getQName (i)).append ('=').append (aAttrs.getValue (i));
      m_aEvents.add (aSB.toString ());
    }

    @Override
    public void endElement (final String sURI, final String sLocalName, final String sQName)
    {
      m_aEvents.add ("</" + sLocalName);
    }

    @Override
    public void characters (final char [] aCh, final int nStart, final int nLength)
    {
      m_aEvents.add (new String (aCh, nStart, nLength));
    }

    @Override
    public void warning (final SAXParseException ex)
    {
      m_aWarnings.add (ex);
    }

    @Override
    public void error (final SAXParseException ex)
    {
      m_aErrors.add (ex);
    }

    @Override
    public void fatalError (final SAXParseException ex)
    {
      m_aFatalErrors.add (ex);
    }
  }

  @NonNull
  private static Schema _schema () throws Exception
  {
    return SchemaFactory.newDefaultInstance ().newSchema (new StreamSource (new NonBlockingStringReader (XSD)));
  }

  @NonNull
  private static Recorder _parse (@NonNull final SchemaValidatingXMLReader aReader, @NonNull final String sXml) throws Exception
  {
    final Recorder aRec = new Recorder ();
    aReader.setContentHandler (aRec);
    aReader.setErrorHandler (aRec);
    aReader.parse (new InputSource (new NonBlockingStringReader (sXml)));
    return aRec;
  }

  @Test
  public void testValidDocument () throws Exception
  {
    final SchemaValidatingXMLReader aReader = new SchemaValidatingXMLReader (new PhXmlXMLReader (), _schema ());
    final Recorder aRec = _parse (aReader, "<root xmlns='urn:t'><n>1</n><n>2</n></root>");
    assertEquals (0, aRec.m_aErrors.size ());
    // the content handler gets the events (with the default attribute of the schema)
    assertEquals ("[xmlns:=urn:t, <{urn:t}root a=dflt, <{urn:t}n, 1, </n, <{urn:t}n, 2, </n, </root]", aRec.m_aEvents.toString ());
  }

  @Test
  public void testErrorsWithLocations () throws Exception
  {
    final SchemaValidatingXMLReader aReader = new SchemaValidatingXMLReader (new PhXmlXMLReader (), _schema ());
    final Recorder aRec = _parse (aReader, "<root xmlns='urn:t'>\n<n>1</n>\n<n>abc</n>\n<x/>\n</root>");
    assertEquals (aRec.m_aErrors.toString (), 3, aRec.m_aErrors.size ());
    // 'abc' is no int (reported for the value and the element) on line 3, x is not allowed on line 4
    assertEquals (3, aRec.m_aErrors.get (0).getLineNumber ());
    assertEquals (3, aRec.m_aErrors.get (1).getLineNumber ());
    assertEquals (4, aRec.m_aErrors.get (2).getLineNumber ());
    assertTrue (aRec.m_aErrors.get (0).getColumnNumber () > 0);
    // the events go on after errors
    assertTrue (aRec.m_aEvents.toString (), aRec.m_aEvents.contains ("</root"));
  }

  @Test
  public void testSystemIDInErrors () throws Exception
  {
    final File aFile = m_aTmp.newFile ("doc.xml");
    Files.writeString (aFile.toPath (), "<root xmlns='urn:t'><n>x</n></root>", StandardCharsets.UTF_8);
    final SchemaValidatingXMLReader aReader = new SchemaValidatingXMLReader (new PhXmlXMLReader (), _schema ());
    final Recorder aRec = new Recorder ();
    aReader.setErrorHandler (aRec);
    aReader.parse (aFile.toURI ().toString ());
    assertFalse (aRec.m_aErrors.isEmpty ());
    assertEquals (aFile.toURI ().toString (), aRec.m_aErrors.get (0).getSystemId ());
  }

  @Test
  public void testWithoutErrorHandler () throws Exception
  {
    // without error handler, the ValidatorHandler throws on the first error
    final SchemaValidatingXMLReader aReader = new SchemaValidatingXMLReader (new PhXmlXMLReader (), _schema ());
    aReader.parse (new InputSource (new NonBlockingStringReader ("<root xmlns='urn:t'><n>1</n></root>")));
    try
    {
      aReader.parse (new InputSource (new NonBlockingStringReader ("<root xmlns='urn:t'><n>x</n></root>")));
      fail ();
    }
    catch (final SAXParseException ex)
    {
      assertEquals (1, ex.getLineNumber ());
    }
  }

  @Test
  public void testFatalError () throws Exception
  {
    final SchemaValidatingXMLReader aReader = new SchemaValidatingXMLReader (new PhXmlXMLReader (), _schema ());
    final Recorder aRec = new Recorder ();
    aReader.setErrorHandler (aRec);
    try
    {
      aReader.parse (new InputSource (new NonBlockingStringReader ("<root xmlns='urn:t'><n>1</n>")));
      fail ();
    }
    catch (final SAXParseException ex)
    {
      assertEquals (1, aRec.m_aFatalErrors.size ());
      assertSame (ex, aRec.m_aFatalErrors.get (0));
    }
  }

  @Test
  public void testNamespacesAreSwitchedOnDuringTheParse () throws Exception
  {
    final PhXmlXMLReader aInner = new PhXmlXMLReader ();
    aInner.setFeature ("http://xml.org/sax/features/namespaces", false);
    final SchemaValidatingXMLReader aReader = new SchemaValidatingXMLReader (aInner, _schema ());
    final Recorder aRec = _parse (aReader, "<p:root xmlns:p='urn:t'><p:n>1</p:n></p:root>");
    assertEquals (0, aRec.m_aErrors.size ());
    assertTrue (aRec.m_aEvents.toString (), aRec.m_aEvents.contains ("<{urn:t}n"));
    // restored afterwards
    assertFalse (aInner.getFeature ("http://xml.org/sax/features/namespaces"));
    assertFalse (aReader.getFeature ("http://xml.org/sax/features/namespaces"));
  }

  @Test
  public void testDelegation () throws Exception
  {
    final PhXmlXMLReader aInner = new PhXmlXMLReader ();
    final SchemaValidatingXMLReader aReader = new SchemaValidatingXMLReader (aInner, _schema ());
    final Recorder aRec = new Recorder ();
    assertNull (aReader.getContentHandler ());
    assertNull (aReader.getErrorHandler ());
    aReader.setContentHandler (aRec);
    aReader.setErrorHandler (aRec);
    assertSame (aRec, aReader.getContentHandler ());
    assertSame (aRec, aReader.getErrorHandler ());
    // DTD handler and entity resolver are the ones of the inner reader
    aReader.setDTDHandler (aRec);
    aReader.setEntityResolver (aRec);
    assertSame (aRec, aReader.getDTDHandler ());
    assertSame (aRec, aReader.getEntityResolver ());
    assertSame (aRec, aInner.getDTDHandler ());
    assertSame (aRec, aInner.getEntityResolver ());
    // features and properties as well
    aReader.setFeature (PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE, true);
    assertTrue (aInner.getFeature (PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE));
    assertTrue (aReader.getFeature (PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE));
    aReader.setProperty ("jdk.xml.maxElementDepth", "3");
    assertEquals (Integer.valueOf (3), aInner.getProperty ("jdk.xml.maxElementDepth"));
    assertEquals (Integer.valueOf (3), aReader.getProperty ("jdk.xml.maxElementDepth"));
    try
    {
      aReader.parse (new InputSource (new NonBlockingStringReader ("<!DOCTYPE root><root xmlns='urn:t'><n>1</n></root>")));
      fail ();
    }
    catch (final SAXParseException ex)
    {
      assertTrue (ex.getMessage (), ex.getMessage ().contains ("DOCTYPE is disallowed"));
    }
  }

  @Test
  public void testDTDHandlerAndEntities () throws Exception
  {
    // the DTD is processed by the inner reader: entities are expanded before validation
    final SchemaValidatingXMLReader aReader = new SchemaValidatingXMLReader (new PhXmlXMLReader (), _schema ());
    final List <String> aNotations = new ArrayList <> ();
    aReader.setDTDHandler (new DefaultHandler2 ()
    {
      @Override
      public void notationDecl (final String sName, final String sPublicID, final String sSystemID)
      {
        aNotations.add (sName);
      }
    });
    final Recorder aRec = _parse (aReader, "<!DOCTYPE root [<!NOTATION gif PUBLIC 'gif'><!ENTITY num '42'>]><root xmlns='urn:t'><n>&num;</n></root>");
    assertEquals (aRec.m_aErrors.toString (), 0, aRec.m_aErrors.size ());
    assertEquals ("[gif]", aNotations.toString ());
    assertTrue (aRec.m_aEvents.toString (), aRec.m_aEvents.contains ("42"));
  }

  @Test
  public void testEntityResolverResolvesSchemaLocationHints () throws Exception
  {
    // with a schema that takes its components from the xsi:schemaLocation hints, the hints are resolved
    // through the reader's EntityResolver, as the JDK parser does
    final String sXsd = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema' targetNamespace='urn:t' xmlns='urn:t'>" +
                        "<xs:element name='root' type='xs:int'/></xs:schema>";
    final Schema aSchema = SchemaFactory.newInstance (XMLConstants.W3C_XML_SCHEMA_NS_URI).newSchema ();
    final SchemaValidatingXMLReader aReader = new SchemaValidatingXMLReader (new PhXmlXMLReader (), aSchema);
    final List <String> aResolved = new ArrayList <> ();
    aReader.setEntityResolver ( (sPublicID, sSystemID) -> {
      aResolved.add (sSystemID);
      return "http://example.invalid/schema.xsd".equals (sSystemID) ? new InputSource (new NonBlockingStringReader (sXsd)) : null;
    });
    final Recorder aRec = _parse (aReader,
                                  "<root xmlns='urn:t' xmlns:xsi='http://www.w3.org/2001/XMLSchema-instance'" +
                                           " xsi:schemaLocation='urn:t http://example.invalid/schema.xsd'>abc</root>");
    assertEquals ("[http://example.invalid/schema.xsd]", aResolved.toString ());
    // 'abc' is no xs:int
    assertFalse (aRec.m_aErrors.toString (), aRec.m_aErrors.isEmpty ());
  }

  @NonNull
  private static Exception _parseWithFailingResolver (@NonNull final Exception aFailure) throws Exception
  {
    final Schema aSchema = SchemaFactory.newInstance (XMLConstants.W3C_XML_SCHEMA_NS_URI).newSchema ();
    final SchemaValidatingXMLReader aReader = new SchemaValidatingXMLReader (new PhXmlXMLReader (), aSchema);
    aReader.setEntityResolver ( (sPublicID, sSystemID) -> {
      if (aFailure instanceof final IOException aIOEx)
        throw aIOEx;
      throw (SAXException) aFailure;
    });
    try
    {
      aReader.parse (new InputSource (new NonBlockingStringReader ("<root xmlns='urn:t' xmlns:xsi='http://www.w3.org/2001/XMLSchema-instance'" +
                                                                   " xsi:schemaLocation='urn:t http://example.invalid/schema.xsd'/>")));
      fail ();
      return null;
    }
    catch (final IOException | SAXException ex)
    {
      return ex;
    }
  }

  @Test
  public void testEntityResolverFailureForSchemaLocationHint () throws Exception
  {
    // a checked exception of the entity resolver reaches the caller of parse unchanged
    final IOException aIOEx = new IOException ("not found");
    assertSame (aIOEx, _parseWithFailingResolver (aIOEx));
    final SAXException aSAXEx = new SAXException ("refused");
    assertSame (aSAXEx, _parseWithFailingResolver (aSAXEx));
  }

  /** A byte stream that remembers whether it was closed */
  private static final class TrackedInputStream extends NonBlockingByteArrayInputStream
  {
    private boolean m_bClosed;

    TrackedInputStream (final byte @NonNull [] aBytes)
    {
      super (aBytes);
    }

    @Override
    public void close ()
    {
      m_bClosed = true;
      super.close ();
    }
  }

  @NonNull
  private String _missingSchemaURI ()
  {
    // a file that does not exist: a fallback to the hint never reaches the network
    return new File (m_aTmp.getRoot (), "missing.xsd").toURI ().toString ();
  }

  /**
   * Parses a document with an xsi:schemaLocation hint to a missing file, with a schema that takes
   * its components from the hints, and the given resolver for the hint.
   *
   * @return The recorder, with the SAXParseException that ended the parse if any
   */
  @NonNull
  private Recorder _parseWithHintResolver (@NonNull final EntityResolver aResolver) throws Exception
  {
    final Schema aSchema = SchemaFactory.newInstance (XMLConstants.W3C_XML_SCHEMA_NS_URI).newSchema ();
    final SchemaValidatingXMLReader aReader = new SchemaValidatingXMLReader (new PhXmlXMLReader (), aSchema);
    aReader.setEntityResolver (aResolver);
    final Recorder aRec = new Recorder ();
    aReader.setContentHandler (aRec);
    aReader.setErrorHandler (aRec);
    try
    {
      aReader.parse (new InputSource (new NonBlockingStringReader ("<root xmlns='urn:t' xmlns:xsi='http://www.w3.org/2001/XMLSchema-instance'" +
                                                                   " xsi:schemaLocation='urn:t " +
                                                                   _missingSchemaURI () +
                                                                   "'>abc</root>")));
    }
    catch (final SAXParseException ex)
    {
      aRec.m_aThrown = ex;
    }
    return aRec;
  }

  private static boolean _containsKey (@NonNull final List <SAXParseException> aList, @NonNull final String sKey)
  {
    // Xerces messages start with their key in every locale
    for (final SAXParseException ex : aList)
      if (ex.getMessage () != null && ex.getMessage ().startsWith (sKey))
        return true;
    return false;
  }

  @Test
  public void testRuntimeExceptionOfResolverForSchemaLocationHint () throws Exception
  {
    // like the JDK: an unchecked exception of the resolver reaches the caller unchanged
    final IllegalStateException aFailure = new IllegalStateException ("rt");
    try
    {
      _parseWithHintResolver ( (sPublicID, sSystemID) -> {
        throw aFailure;
      });
      fail ();
    }
    catch (final IllegalStateException ex)
    {
      assertSame (aFailure, ex);
    }
  }

  @Test
  public void testResolverReturnsEmptyInputSourceForSchemaLocationHint () throws Exception
  {
    // like the JDK: an InputSource without stream and system ID (or with a public ID only) loads
    // nothing and the hint itself is not opened, so there is no warning; no schema is found for the
    // element
    final InputSource aPublicOnly = new InputSource ();
    aPublicOnly.setPublicId ("-//X//Y");
    for (final InputSource aSrc : new InputSource [] { new InputSource (), aPublicOnly })
    {
      final Recorder aRec = _parseWithHintResolver ( (sPublicID, sSystemID) -> aSrc);
      assertFalse (aRec.m_aWarnings.toString (), _containsKey (aRec.m_aWarnings, "schema_reference.4"));
      assertTrue (aRec.m_aErrors.toString (), _containsKey (aRec.m_aErrors, "cvc-elt.1.a"));
      assertEquals (0, aRec.m_aFatalErrors.size ());
      assertNull (aRec.m_aThrown);
    }
  }

  @Test
  public void testResolverReturnsUnreadableSchemaForSchemaLocationHint () throws Exception
  {
    // like the JDK: an empty stream and bytes that are no UTF-8 are fatal errors of the schema
    // document, thrown by the parse; the stream is closed
    for (final byte [] aContent : new byte [] [] { new byte [0], { 0, (byte) 0xff, 1, 2, '<', '<' } })
    {
      final TrackedInputStream aIS = new TrackedInputStream (aContent);
      final Recorder aRec = _parseWithHintResolver ( (sPublicID, sSystemID) -> new InputSource (aIS));
      assertEquals (1, aRec.m_aFatalErrors.size ());
      assertNotNull (aRec.m_aThrown);
      assertTrue (aIS.m_bClosed);
    }
  }

  @Test
  public void testResolverReturnsNoSchemaForSchemaLocationHint () throws Exception
  {
    // like the JDK: a well-formed document that is no schema gives errors, the parse goes on
    final TrackedInputStream aIS = new TrackedInputStream ("<foo/>".getBytes (StandardCharsets.UTF_8));
    final Recorder aRec = _parseWithHintResolver ( (sPublicID, sSystemID) -> new InputSource (aIS));
    assertTrue (aRec.m_aErrors.toString (), _containsKey (aRec.m_aErrors, "s4s-elt-schema-ns"));
    assertTrue (aRec.m_aErrors.toString (), _containsKey (aRec.m_aErrors, "cvc-elt.1.a"));
    assertEquals (0, aRec.m_aFatalErrors.size ());
    assertNull (aRec.m_aThrown);
    assertTrue (aRec.m_aEvents.toString (), aRec.m_aEvents.contains ("</root"));
    assertTrue (aIS.m_bClosed);
  }

  @Test
  public void testResolverReturnsFailingStreamForSchemaLocationHint () throws Exception
  {
    // like the JDK: the validator reports an IOException while reading a schema document as
    // warning and goes on without the schema
    final Recorder aRec = _parseWithHintResolver ( (sPublicID, sSystemID) -> new InputSource (new InputStream ()
    {
      @Override
      public int read () throws IOException
      {
        throw new IOException ("read failed");
      }
    }));
    assertTrue (aRec.m_aWarnings.toString (), _containsKey (aRec.m_aWarnings, "schema_reference.4"));
    assertTrue (aRec.m_aErrors.toString (), _containsKey (aRec.m_aErrors, "cvc-elt.1.a"));
    assertEquals (0, aRec.m_aFatalErrors.size ());
    assertNull (aRec.m_aThrown);
  }

  @Test
  public void testEntityResolver2ArgumentsForSchemaLocationHint () throws Exception
  {
    // like the JDK, via the JAXP factory: an EntityResolver2 gets no entity name, the base URI of
    // the document and the absolute system ID; with use-entity-resolver2 off the SAX1 method is
    // called with the absolute system ID
    final String sDocURI = new File (m_aTmp.getRoot (), "doc.xml").toURI ().toString ();
    final String sHintURI = new File (new File (m_aTmp.getRoot (), "sub"), "s.xsd").toURI ().toString ();
    for (final boolean bUseResolver2 : new boolean [] { true, false })
    {
      final PhXmlSAXParserFactory aSPF = new PhXmlSAXParserFactory ();
      aSPF.setNamespaceAware (true);
      aSPF.setFeature ("http://xml.org/sax/features/use-entity-resolver2", bUseResolver2);
      aSPF.setSchema (SchemaFactory.newInstance (XMLConstants.W3C_XML_SCHEMA_NS_URI).newSchema ());
      final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
      final List <String> aCalls = new ArrayList <> ();
      aReader.setEntityResolver (new DefaultHandler2 ()
      {
        @Override
        public InputSource resolveEntity (final String sName,
                                          final String sPublicID,
                                          final String sBaseURI,
                                          final String sSystemID)
        {
          aCalls.add ("2:" + sName + "|" + sPublicID + "|" + sBaseURI + "|" + sSystemID);
          return null;
        }

        @Override
        public InputSource resolveEntity (final String sPublicID, final String sSystemID)
        {
          aCalls.add ("1:" + sPublicID + "|" + sSystemID);
          return null;
        }
      });
      aReader.setErrorHandler (new Recorder ());
      final InputSource aSrc = new InputSource (new NonBlockingStringReader ("<root xmlns='urn:t' xmlns:xsi='http://www.w3.org/2001/XMLSchema-instance'" +
                                                                             " xsi:schemaLocation='urn:t sub/s.xsd'/>"));
      aSrc.setSystemId (sDocURI);
      aReader.parse (aSrc);
      if (bUseResolver2)
        assertEquals ("[2:null|null|" + sDocURI + "|" + sHintURI + "]", aCalls.toString ());
      else
        assertEquals ("[1:null|" + sHintURI + "]", aCalls.toString ());
    }
  }
}
