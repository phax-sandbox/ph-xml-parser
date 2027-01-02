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
package com.helger.xmlparser.stax;

import static com.helger.xmlparser.stax.StaxTestHelper.events;
import static com.helger.xmlparser.stax.StaxTestHelper.factories;
import static com.helger.xmlparser.stax.StaxTestHelper.list;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.FilterInputStream;
import java.io.FilterReader;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.stream.XMLEventReader;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLReporter;
import javax.xml.stream.XMLResolver;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.util.XMLEventAllocator;
import javax.xml.transform.Source;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamSource;

import org.jspecify.annotations.NonNull;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.sax.PhXmlXMLReader;

/**
 * Tests of {@link PhXmlXMLInputFactory}: properties, input kinds, close semantics and the
 * {@link XMLResolver} adaptation, including resolvers that fail or return unusable results.
 *
 * @author Philip Helger
 */
public final class PhXmlXMLInputFactoryTest
{
  @Rule
  public final TemporaryFolder m_aTempFolder = new TemporaryFolder ();

  /**
   * A stream that records whether it was closed.
   */
  private static final class TrackingInputStream extends FilterInputStream
  {
    private boolean m_bClosed;

    TrackingInputStream (@NonNull final String s)
    {
      super (new NonBlockingByteArrayInputStream (s.getBytes (StandardCharsets.UTF_8)));
    }

    @Override
    public void close ()
    {
      m_bClosed = true;
    }

    boolean isClosed ()
    {
      return m_bClosed;
    }
  }

  /**
   * A reader that records whether it was closed.
   */
  private static final class TrackingReader extends FilterReader
  {
    private boolean m_bClosed;

    TrackingReader (@NonNull final String s)
    {
      super (new NonBlockingStringReader (s));
    }

    @Override
    public void close ()
    {
      m_bClosed = true;
    }

    boolean isClosed ()
    {
      return m_bClosed;
    }
  }

  @Test
  public void testDefaults ()
  {
    final XMLInputFactory aFactory = new PhXmlXMLInputFactory ();
    assertEquals (Boolean.TRUE, aFactory.getProperty (XMLInputFactory.IS_NAMESPACE_AWARE));
    assertEquals (Boolean.FALSE, aFactory.getProperty (XMLInputFactory.IS_VALIDATING));
    assertEquals (Boolean.FALSE, aFactory.getProperty (XMLInputFactory.IS_COALESCING));
    assertEquals (Boolean.TRUE, aFactory.getProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES));
    assertEquals (Boolean.TRUE, aFactory.getProperty (XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES));
    assertEquals (Boolean.TRUE, aFactory.getProperty (XMLInputFactory.SUPPORT_DTD));
    assertNull (aFactory.getProperty (XMLInputFactory.REPORTER));
    assertNull (aFactory.getProperty (XMLInputFactory.RESOLVER));
    assertNull (aFactory.getProperty (XMLInputFactory.ALLOCATOR));
    assertEquals (Boolean.FALSE, aFactory.getProperty (PhXmlXMLInputFactory.PROPERTY_REPORT_CDATA_EVENT));
    assertEquals ("all", aFactory.getProperty (XMLConstants.ACCESS_EXTERNAL_DTD));
    assertEquals (Integer.valueOf (64000), aFactory.getProperty ("jdk.xml.entityExpansionLimit"));
    assertEquals (EParserFlavour.FAST, aFactory.getProperty (PhXmlXMLReader.PROPERTY_FLAVOUR));
  }

  @Test
  public void testFlavours ()
  {
    assertEquals (EParserFlavour.FAST, new PhXmlXMLInputFactory ().getFlavour ());
    assertEquals (EParserFlavour.FAST, new PhXmlFastXMLInputFactory ().getFlavour ());
    assertEquals (EParserFlavour.COMPACT, new PhXmlCompactXMLInputFactory ().getFlavour ());
    final PhXmlXMLInputFactory aFactory = new PhXmlXMLInputFactory ();
    aFactory.setProperty (PhXmlXMLReader.PROPERTY_FLAVOUR, "compact");
    assertEquals (EParserFlavour.COMPACT, aFactory.getFlavour ());
    try
    {
      aFactory.setProperty (PhXmlXMLReader.PROPERTY_FLAVOUR, "nope");
      fail ();
    }
    catch (final IllegalArgumentException ex)
    {
      // expected
    }
  }

  @Test
  public void testProperties ()
  {
    final XMLInputFactory aFactory = new PhXmlXMLInputFactory ();
    // strings are accepted for booleans
    aFactory.setProperty (XMLInputFactory.IS_COALESCING, "true");
    assertEquals (Boolean.TRUE, aFactory.getProperty (XMLInputFactory.IS_COALESCING));
    try
    {
      aFactory.setProperty (XMLInputFactory.IS_COALESCING, "maybe");
      fail ();
    }
    catch (final IllegalArgumentException ex)
    {
      // expected
    }
    // validation is supported (unlike with the JDK)
    aFactory.setProperty (XMLInputFactory.IS_VALIDATING, Boolean.TRUE);
    assertEquals (Boolean.TRUE, aFactory.getProperty (XMLInputFactory.IS_VALIDATING));

    aFactory.setProperty ("jdk.xml.entityExpansionLimit", "10");
    assertEquals (Integer.valueOf (10), aFactory.getProperty ("jdk.xml.entityExpansionLimit"));
    aFactory.setProperty ("http://www.oracle.com/xml/jaxp/properties/entityExpansionLimit", Integer.valueOf (11));
    assertEquals (Integer.valueOf (11), aFactory.getProperty ("jdk.xml.entityExpansionLimit"));
    try
    {
      aFactory.setProperty ("jdk.xml.entityExpansionLimit", "many");
      fail ();
    }
    catch (final IllegalArgumentException ex)
    {
      // expected
    }

    for (final String sName : new String [] { "urn:unknown",
                                              "jdk.xml.unknown",
                                              XMLConstants.FEATURE_SECURE_PROCESSING,
                                              XMLConstants.ACCESS_EXTERNAL_SCHEMA })
    {
      assertFalse (sName, aFactory.isPropertySupported (sName));
      try
      {
        aFactory.setProperty (sName, Boolean.TRUE);
        fail (sName);
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
      try
      {
        aFactory.getProperty (sName);
        fail (sName);
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
    }
    assertTrue (aFactory.isPropertySupported (XMLInputFactory.ALLOCATOR));
    assertTrue (aFactory.isPropertySupported ("jdk.xml.maxElementDepth"));
    assertTrue (aFactory.isPropertySupported (XMLConstants.ACCESS_EXTERNAL_DTD));
    assertFalse (aFactory.isPropertySupported (null));

    try
    {
      aFactory.setProperty (XMLInputFactory.REPORTER, "no reporter");
      fail ();
    }
    catch (final IllegalArgumentException ex)
    {
      // expected
    }
    final XMLResolver aResolver = (sPub, sSys, sBase, sNS) -> null;
    aFactory.setProperty (XMLInputFactory.RESOLVER, aResolver);
    assertSame (aResolver, aFactory.getXMLResolver ());
    final PhXmlXMLEventAllocator aAllocator = new PhXmlXMLEventAllocator ();
    aFactory.setEventAllocator (aAllocator);
    assertSame (aAllocator, aFactory.getProperty (XMLInputFactory.ALLOCATOR));
  }

  @Test
  public void testLimits () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      aFactory.setProperty ("jdk.xml.maxElementDepth", Integer.valueOf (2));
      assertEquals (6, events (aFactory, "<a><b/></a>").size ());
      try
      {
        events (aFactory, "<a><b><c/></b></a>");
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
    }
  }

  @Test
  public void testInputKinds () throws Exception
  {
    final File aFile = m_aTempFolder.newFile ("doc.xml");
    Files.writeString (aFile.toPath (), "<?xml version='1.0' encoding='UTF-8'?><a>ä</a>");
    final String sURI = aFile.toURI ().toString ();
    final byte [] aLatin1 = "<a>ä</a>".getBytes (StandardCharsets.ISO_8859_1);
    final byte [] aUTF8 = "<a>ä</a>".getBytes (StandardCharsets.UTF_8);
    for (final XMLInputFactory aFactory : factories ())
    {
      final List <Function <XMLInputFactory, XMLStreamReader>> aCreators = new ArrayList <> ();
      aCreators.add (f -> _create (() -> f.createXMLStreamReader (new NonBlockingStringReader ("<a>ä</a>"))));
      aCreators.add (f -> _create (() -> f.createXMLStreamReader ("urn:x", new NonBlockingStringReader ("<a>ä</a>"))));
      aCreators.add (f -> _create (() -> f.createXMLStreamReader (new NonBlockingByteArrayInputStream (aLatin1), "ISO-8859-1")));
      aCreators.add (f -> _create (() -> f.createXMLStreamReader (new StreamSource (sURI))));
      aCreators.add (f -> _create (() -> f.createXMLStreamReader (new StreamSource (new NonBlockingStringReader ("<a>ä</a>")))));
      aCreators.add (f -> _create (() -> f.createXMLStreamReader (new StreamSource (new NonBlockingByteArrayInputStream (aUTF8),
                                                                                    sURI))));
      for (final Function <XMLInputFactory, XMLStreamReader> aCreator : aCreators)
      {
        final XMLStreamReader aReader = aCreator.apply (aFactory);
        aReader.nextTag ();
        assertEquals ("ä", aReader.getElementText ());
        aReader.close ();
      }

      // the system ID is the base and the location's system ID
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new StreamSource (sURI));
      aReader.nextTag ();
      assertEquals (sURI, aReader.getLocation ().getSystemId ());
      aReader.close ();
    }
  }

  private interface IStaxCreator
  {
    XMLStreamReader create () throws XMLStreamException;
  }

  private static XMLStreamReader _create (@NonNull final IStaxCreator aCreator)
  {
    try
    {
      return aCreator.create ();
    }
    catch (final XMLStreamException ex)
    {
      throw new IllegalStateException (ex);
    }
  }

  @Test
  public void testInvalidInputs () throws Exception
  {
    final XMLInputFactory aFactory = new PhXmlXMLInputFactory ();
    try
    {
      aFactory.createXMLStreamReader (new DOMSource (DocumentBuilderFactory.newDefaultInstance ()
                                                                           .newDocumentBuilder ()
                                                                           .newDocument ()));
      fail ();
    }
    catch (final UnsupportedOperationException ex)
    {
      assertTrue (ex.getMessage (), ex.getMessage ().contains ("DOMSource"));
    }
    try
    {
      aFactory.createXMLStreamReader ((InputStream) null);
      fail ();
    }
    catch (final XMLStreamException ex)
    {
      // expected
    }
    try
    {
      // a stream source without anything to read
      aFactory.createXMLStreamReader (new StreamSource ());
      fail ();
    }
    catch (final XMLStreamException ex)
    {
      // expected
    }
    try
    {
      aFactory.createFilteredReader ((XMLStreamReader) null, r -> true);
      fail ();
    }
    catch (final XMLStreamException ex)
    {
      // expected
    }
  }

  @Test
  public void testCallerStreamsStayOpen () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      // read to the end
      final TrackingInputStream aIS = new TrackingInputStream ("<a/>");
      XMLStreamReader aReader = aFactory.createXMLStreamReader (aIS);
      while (aReader.hasNext ())
        aReader.next ();
      aReader.close ();
      assertFalse (aIS.isClosed ());

      // closed early
      final TrackingReader aR = new TrackingReader ("<a><b/></a>");
      aReader = aFactory.createXMLStreamReader (aR);
      aReader.next ();
      aReader.close ();
      assertFalse (aR.isClosed ());

      // after an error
      final TrackingInputStream aIS2 = new TrackingInputStream ("<a><b></a>");
      aReader = aFactory.createXMLStreamReader (new StreamSource (aIS2));
      try
      {
        while (aReader.hasNext ())
          aReader.next ();
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
      assertFalse (aIS2.isClosed ());
    }
  }

  @Test
  public void testResolverStreamsAreClosed () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final List <TrackingInputStream> aOpened = new ArrayList <> ();
      aFactory.setXMLResolver ((sPub, sSys, sBase, sNS) -> {
        final TrackingInputStream ret = new TrackingInputStream ("<!ENTITY e 'v'>");
        aOpened.add (ret);
        return ret;
      });
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<!DOCTYPE a SYSTEM 'a.dtd'><a>&e;</a>"));
      while (aReader.hasNext ())
        aReader.next ();
      assertEquals (1, aOpened.size ());
      // what the reader opened itself (from the resolver) is closed
      assertTrue (aOpened.get (0).isClosed ());
    }
  }

  @Test
  public void testResolverArguments () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final List <String> aCalls = new ArrayList <> ();
      aFactory.setXMLResolver ((sPub, sSys, sBase, sNS) -> {
        aCalls.add (sPub + "|" + sSys + "|" + sBase + "|" + sNS);
        return sSys.endsWith (".dtd") ? new NonBlockingByteArrayInputStream ("<!ENTITY % p SYSTEM 'p.ent'>%p;".getBytes (StandardCharsets.UTF_8))
                                      : sSys.endsWith (".ent") ? new NonBlockingStringReader ("<!ENTITY e SYSTEM 'sub/e.xml'>")
                                                               : new StreamSource (new NonBlockingStringReader ("ext<b/>"));
      });
      assertEquals (list ("SD", "DTD:<!DOCTYPE a PUBLIC 'pid' 'a.dtd'>", "SE:a", "C:ext", "SE:b", "EE:b", "EE:a", "ED"),
                    _events (aFactory, "<!DOCTYPE a PUBLIC 'pid' 'a.dtd'><a>&e;</a>"));
      // the system ID as written, the base URI apart, no namespace
      assertEquals (list ("pid|a.dtd|http://example.org/dir/doc.xml|null",
                          "null|p.ent|http://example.org/dir/a.dtd|null",
                          "null|sub/e.xml|http://example.org/dir/p.ent|null"), aCalls);
    }
  }

  @NonNull
  private static List <String> _events (@NonNull final XMLInputFactory aFactory,
                                        @NonNull final String sXml) throws XMLStreamException
  {
    final XMLStreamReader aReader = aFactory.createXMLStreamReader ("http://example.org/dir/doc.xml",
                                                                    new NonBlockingStringReader (sXml));
    final List <String> ret = new ArrayList <> ();
    ret.add (StaxTestHelper.describe (aReader));
    while (aReader.hasNext ())
    {
      aReader.next ();
      ret.add (StaxTestHelper.describe (aReader));
    }
    aReader.close ();
    return ret;
  }

  @Test
  public void testResolverDefaultResolution () throws Exception
  {
    final File aDtd = m_aTempFolder.newFile ("a.dtd");
    Files.writeString (aDtd.toPath (), "<!ENTITY e 'fromfile'>");
    final File aDoc = m_aTempFolder.newFile ("doc.xml");
    Files.writeString (aDoc.toPath (), "<!DOCTYPE a SYSTEM 'a.dtd'><a>&e;</a>");
    for (final Object aResult : new Object [] { null, "a string", Integer.valueOf (5) })
      for (final XMLInputFactory aFactory : factories ())
      {
        // null and results of other types: the default resolution
        aFactory.setXMLResolver ((sPub, sSys, sBase, sNS) -> aResult);
        final XMLStreamReader aReader = aFactory.createXMLStreamReader (new StreamSource (aDoc.toURI ().toString ()));
        // nextTag does not skip the DTD (as with the JDK)
        assertEquals (XMLStreamConstants.DTD, aReader.next ());
        aReader.nextTag ();
        assertEquals ("fromfile", aReader.getElementText ());
        aReader.close ();
      }
  }

  @Test
  public void testFailingResolver () throws Exception
  {
    final String [] aDocs = { "<!DOCTYPE a SYSTEM 'a.dtd'><a/>",
                              "<!DOCTYPE a [<!ENTITY e SYSTEM 'e.xml'>]><a>&e;</a>",
                              "<!DOCTYPE a [<!ENTITY % p SYSTEM 'p.ent'>%p;]><a/>" };
    for (final XMLInputFactory aFactory : factories ())
      for (final String sDoc : aDocs)
      {
        // the resolver's own exception is passed on unchanged
        final XMLStreamException aOwn = new XMLStreamException ("resolver failed");
        aFactory.setXMLResolver ((sPub, sSys, sBase, sNS) -> { throw aOwn; });
        try
        {
          events (aFactory, sDoc);
          fail (sDoc);
        }
        catch (final XMLStreamException ex)
        {
          assertSame (sDoc, aOwn, ex);
        }

        // a runtime exception too
        final IllegalStateException aRT = new IllegalStateException ("boom");
        aFactory.setXMLResolver ((sPub, sSys, sBase, sNS) -> { throw aRT; });
        try
        {
          events (aFactory, sDoc);
          fail (sDoc);
        }
        catch (final IllegalStateException ex)
        {
          assertSame (sDoc, aRT, ex);
        }

        // an empty stream source: nothing to read
        aFactory.setXMLResolver ((sPub, sSys, sBase, sNS) -> new StreamSource ());
        try
        {
          events (aFactory, sDoc);
          fail (sDoc);
        }
        catch (final XMLStreamException ex)
        {
          // expected
        }

        // garbage content: malformed
        aFactory.setXMLResolver ((sPub, sSys, sBase, sNS) -> new NonBlockingStringReader ("<!ENTITY <<garbage"));
        try
        {
          events (aFactory, sDoc);
          fail (sDoc);
        }
        catch (final XMLStreamException ex)
        {
          // expected
        }
      }
  }

  @Test
  public void testAccessExternalDtd () throws Exception
  {
    final File aDtd = m_aTempFolder.newFile ("a.dtd");
    Files.writeString (aDtd.toPath (), "<!ENTITY e 'fromfile'>");
    final String sXml = "<!DOCTYPE a SYSTEM '" + aDtd.toURI () + "'><a>&e;</a>";
    for (final XMLInputFactory aFactory : factories ())
    {
      assertEquals (list ("SD", "DTD:<!DOCTYPE a SYSTEM '" + aDtd.toURI () + "'>", "SE:a", "C:fromfile", "EE:a", "ED"),
                    events (aFactory, sXml));
      aFactory.setProperty (XMLConstants.ACCESS_EXTERNAL_DTD, "");
      try
      {
        events (aFactory, sXml);
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
    }
  }

  @Test
  public void testExternalEntities () throws Exception
  {
    final File aEnt = m_aTempFolder.newFile ("e.xml");
    Files.writeString (aEnt.toPath (), "ext<b/>text");
    final String sDoctype = "<!DOCTYPE a [<!ENTITY e SYSTEM '" + aEnt.toURI () + "'>]>";
    final String sXml = sDoctype + "<a>&e;</a>";
    for (final XMLInputFactory aFactory : factories ())
    {
      final List <String> aExpanded = list ("SD",
                                            "DTD:" + sDoctype,
                                            "SE:a",
                                            "C:ext",
                                            "SE:b",
                                            "EE:b",
                                            "C:text",
                                            "EE:a",
                                            "ED");
      assertEquals (aExpanded, events (aFactory, sXml));
      // not replacing: external entities are still read (as with the JDK)
      aFactory.setProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.FALSE);
      assertEquals (aExpanded, events (aFactory, sXml));
      // and not supported: a reference with the absolute system ID as text
      aFactory.setProperty (XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
      assertEquals (list ("SD", "DTD:" + sDoctype, "SE:a", "ER:e=" + aEnt.toURI (), "EE:a", "ED"),
                    events (aFactory, sXml));
      // replacing but not supported: silently dropped
      aFactory.setProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.TRUE);
      assertEquals (list ("SD", "DTD:" + sDoctype, "SE:a", "EE:a", "ED"), events (aFactory, sXml));
    }
  }

  /**
   * Reads the document with a resolver that records the system IDs it is asked for.
   *
   * @return The resolved system IDs, then the value of attribute "x" of the root element and its
   *         text
   */
  @NonNull
  private static List <String> _readExternals (@NonNull final XMLInputFactory aFactory) throws XMLStreamException
  {
    final String sXml = "<!DOCTYPE r SYSTEM 'ext.dtd' [<!ENTITY % pe SYSTEM 'pe.ent'>%pe;" +
                        "<!ATTLIST r x CDATA 'dflt'><!ENTITY e 'after'><!ENTITY f 'internal'>]><r>&f;</r>";
    final List <String> ret = new ArrayList <> ();
    aFactory.setXMLResolver ( (sPublicID, sSystemID, sBaseURI, sNamespace) -> {
      ret.add (sSystemID);
      return new NonBlockingByteArrayInputStream ("<!ENTITY e 'fromext'>".getBytes (StandardCharsets.UTF_8));
    });
    final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader (sXml));
    final StringBuilder aText = new StringBuilder ();
    while (aReader.hasNext ())
    {
      final int nEvent = aReader.next ();
      if (nEvent == XMLStreamConstants.START_ELEMENT)
        ret.add ("x=" + aReader.getAttributeValue (null, "x"));
      else
        if (nEvent == XMLStreamConstants.CHARACTERS)
          aText.append (aReader.getText ());
    }
    aReader.close ();
    ret.add (aText.toString ());
    return ret;
  }

  @Test
  public void testIgnoreExternalDtd () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      assertEquals (Boolean.FALSE, aFactory.getProperty (PhXmlXMLInputFactory.PROPERTY_IGNORE_EXTERNAL_DTD));
      assertEquals (Boolean.TRUE, aFactory.getProperty (PhXmlXMLInputFactory.PROPERTY_EXTERNAL_PARAMETER_ENTITIES));
      assertTrue (aFactory.isPropertySupported (PhXmlXMLInputFactory.PROPERTY_IGNORE_EXTERNAL_DTD));
      assertTrue (aFactory.isPropertySupported (PhXmlXMLInputFactory.PROPERTY_EXTERNAL_PARAMETER_ENTITIES));
      assertEquals (list ("pe.ent", "ext.dtd", "x=dflt", "internal"), _readExternals (aFactory));

      // As with the JDK: the external subset is not read, external parameter entities still are
      aFactory.setProperty (PhXmlXMLInputFactory.PROPERTY_IGNORE_EXTERNAL_DTD, Boolean.TRUE);
      assertEquals (Boolean.TRUE, aFactory.getProperty (PhXmlXMLInputFactory.PROPERTY_IGNORE_EXTERNAL_DTD));
      final XMLInputFactory aJdk = XMLInputFactory.newDefaultFactory ();
      aJdk.setProperty (PhXmlXMLInputFactory.PROPERTY_IGNORE_EXTERNAL_DTD, Boolean.TRUE);
      final List <String> aJdkResult = _readExternals (aJdk);
      assertEquals (list ("pe.ent", "x=dflt", "internal"), aJdkResult);
      assertEquals (aJdkResult, _readExternals (aFactory));

      // Nothing external is read. XML 1.0 section 5.1: the declarations after the unread parameter
      // entity reference are not processed (no default for x), those before it are
      aFactory.setProperty (PhXmlXMLInputFactory.PROPERTY_EXTERNAL_PARAMETER_ENTITIES, "false");
      assertEquals (Boolean.FALSE, aFactory.getProperty (PhXmlXMLInputFactory.PROPERTY_EXTERNAL_PARAMETER_ENTITIES));
      assertEquals (list ("x=null", ""), _readExternals (aFactory));

      // Validating reads both anyway
      aFactory.setProperty (XMLInputFactory.IS_VALIDATING, Boolean.TRUE);
      aFactory.setXMLReporter ( (sMessage, sErrorType, aInfo, aLocation) -> {});
      assertEquals (list ("pe.ent", "ext.dtd", "x=dflt", "internal"), _readExternals (aFactory));

      try
      {
        aFactory.setProperty (PhXmlXMLInputFactory.PROPERTY_IGNORE_EXTERNAL_DTD, "maybe");
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
    }
  }

  @Test
  public void testMissingExternalDtd () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      try
      {
        // the JDK goes on without it; ph-xml-parser reports the read error
        events (aFactory, "<!DOCTYPE a SYSTEM 'file:/nonexistent-ph-xml-parser-test/a.dtd'><a/>");
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        assertTrue (ex.getNestedException () != null);
      }
      // without DTD support it is not read
      aFactory.setProperty (XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
      assertEquals (5,
                    events (aFactory, "<!DOCTYPE a SYSTEM 'file:/nonexistent-ph-xml-parser-test/a.dtd'><a/>").size ());
    }
  }

  @Test
  public void testPropertyEdgeCases ()
  {
    final XMLInputFactory aFactory = new PhXmlXMLInputFactory ();
    // boolean strings are case insensitive
    aFactory.setProperty (XMLInputFactory.IS_COALESCING, "TRUE");
    aFactory.setProperty (XMLInputFactory.IS_COALESCING, "False");
    assertEquals (Boolean.FALSE, aFactory.getProperty (XMLInputFactory.IS_COALESCING));
    try
    {
      aFactory.getProperty (null);
      fail ();
    }
    catch (final IllegalArgumentException ex)
    {
      // expected
    }
    try
    {
      aFactory.setProperty (null, Boolean.TRUE);
      fail ();
    }
    catch (final IllegalArgumentException ex)
    {
      // expected
    }

    final XMLReporter aReporter = (sMsg, sType, aInfo, aLoc) -> {};
    aFactory.setProperty (XMLInputFactory.REPORTER, aReporter);
    assertSame (aReporter, aFactory.getXMLReporter ());
    assertSame (aReporter, aFactory.getProperty (XMLInputFactory.REPORTER));
    aFactory.setXMLReporter (null);
    assertNull (aFactory.getProperty (XMLInputFactory.REPORTER));

    for (final String sName : new String [] { XMLInputFactory.RESOLVER, XMLInputFactory.ALLOCATOR })
      try
      {
        aFactory.setProperty (sName, "wrong type");
        fail (sName);
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
    final XMLEventAllocator aAllocator = new PhXmlXMLEventAllocator ();
    aFactory.setProperty (XMLInputFactory.ALLOCATOR, aAllocator);
    assertSame (aAllocator, aFactory.getEventAllocator ());
    aFactory.setProperty (XMLInputFactory.ALLOCATOR, null);
    assertNull (aFactory.getEventAllocator ());

    // a jdk.xml name with a valid value that is no known limit
    try
    {
      aFactory.setProperty ("jdk.xml.unknownLimit", Integer.valueOf (1));
      fail ();
    }
    catch (final IllegalArgumentException ex)
    {
      assertTrue (ex.getMessage (), ex.getMessage ().contains ("not supported"));
    }
  }

  @Test
  public void testAllCreateMethods () throws Exception
  {
    final File aFile = m_aTempFolder.newFile ("doc2.xml");
    Files.writeString (aFile.toPath (), "<a>\u00e4</a>");
    final String sURI = aFile.toURI ().toString ();
    final byte [] aUTF8 = "<a>\u00e4</a>".getBytes (StandardCharsets.UTF_8);
    final byte [] aLatin1 = "<a>\u00e4</a>".getBytes (StandardCharsets.ISO_8859_1);
    for (final XMLInputFactory aFactory : factories ())
    {
      final List <XMLEventReader> aReaders = new ArrayList <> ();
      aReaders.add (aFactory.createXMLEventReader (new StreamSource (sURI)));
      aReaders.add (aFactory.createXMLEventReader (new NonBlockingByteArrayInputStream (aUTF8)));
      aReaders.add (aFactory.createXMLEventReader (new NonBlockingByteArrayInputStream (aLatin1), "ISO-8859-1"));
      aReaders.add (aFactory.createXMLEventReader (sURI, new NonBlockingByteArrayInputStream (aUTF8)));
      aReaders.add (aFactory.createXMLEventReader (sURI, new NonBlockingStringReader ("<a>\u00e4</a>")));
      for (final XMLEventReader aReader : aReaders)
      {
        aReader.nextTag ();
        assertEquals ("\u00e4", aReader.getElementText ());
        aReader.close ();
      }

      // the system ID of the stream is the one of the locations
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (sURI, new NonBlockingByteArrayInputStream (aUTF8));
      aReader.nextTag ();
      assertEquals (sURI, aReader.getLocation ().getSystemId ());
      assertEquals ("\u00e4", aReader.getElementText ());
      aReader.close ();
    }
  }

  @Test
  public void testNullInputs ()
  {
    final XMLInputFactory aFactory = new PhXmlXMLInputFactory ();
    final List <IStaxCreator> aCreators = new ArrayList <> ();
    aCreators.add ( () -> aFactory.createXMLStreamReader ((Reader) null));
    aCreators.add ( () -> aFactory.createXMLStreamReader ("urn:x", (Reader) null));
    aCreators.add ( () -> aFactory.createXMLStreamReader ((Source) null));
    aCreators.add ( () -> aFactory.createXMLStreamReader ("urn:x", (InputStream) null));
    for (final IStaxCreator aCreator : aCreators)
      try
      {
        aCreator.create ();
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
    try
    {
      aFactory.createXMLEventReader ((XMLStreamReader) null);
      fail ();
    }
    catch (final XMLStreamException ex)
    {
      // expected
    }
    try
    {
      aFactory.createFilteredReader ((XMLEventReader) null, e -> true);
      fail ();
    }
    catch (final XMLStreamException ex)
    {
      // expected
    }
  }
}
