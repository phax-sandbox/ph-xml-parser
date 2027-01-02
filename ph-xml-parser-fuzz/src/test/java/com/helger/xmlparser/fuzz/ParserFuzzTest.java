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
package com.helger.xmlparser.fuzz;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParser;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Timeout;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.EntityResolver;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;

import com.code_intelligence.jazzer.junit.DictionaryFile;
import com.code_intelligence.jazzer.junit.FuzzTest;
import com.helger.xmlparser.dom.PhXmlDocumentBuilderFactory;
import com.helger.xmlparser.dom.PhXmlSecureDom;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.sax.PhXmlSAXParserFactory;
import com.helger.xmlparser.sax.PhXmlSecureSax;
import com.helger.xmlparser.stax.PhXmlSecureStax;

/**
 * Jazzer fuzz test of all parser APIs on arbitrary bytes. Every input is parsed with SAX, StAX and
 * both DOM flavours, with the secure presets (with and without a DOCTYPE allowed) and with
 * permissive settings (DTD processing, external entities through a resolver that gives empty
 * content, validation). A finding is:
 * <ul>
 * <li>any exception other than the one the API reports malformed input with
 * (<code>SAXException</code>, <code>IOException</code>, <code>XMLStreamException</code>), and any
 * error (stack overflow, out of memory);</li>
 * <li>a parse that takes longer than the timeout of the method;</li>
 * <li>a secure preset that calls its entity resolver, which would mean an external access;</li>
 * <li>a difference between the fast and the compact flavour (SAX events, StAX events, DOM
 * trees).</li>
 * </ul>
 * Without the environment variable <code>JAZZER_FUZZ</code> only the inputs in
 * <code>ParserFuzzTestInputs/fuzzParsers</code> are run, as a regression test.
 *
 * @author Philip Helger
 */
public final class ParserFuzzTest
{
  private static final EntityResolver FORBIDDEN_RESOLVER = (sPublicID, sSystemID) -> {
    throw new AssertionError ("A secure preset asked for the external entity '" + sSystemID + "'");
  };

  /** Resolves every external entity to empty content, so that nothing is read from anywhere */
  private static final EntityResolver EMPTY_RESOLVER = (sPublicID, sSystemID) -> {
    final InputSource ret = new InputSource (new StringReader (""));
    ret.setSystemId (sSystemID);
    return ret;
  };

  @NonNull
  private static InputSource _source (final byte @NonNull [] aBytes)
  {
    return new InputSource (new ByteArrayInputStream (aBytes));
  }

  @NonNull
  private static String _outcome (@NonNull final Exception ex)
  {
    return ex.getClass ().getName () + ": " + ex.getMessage ();
  }

  private static void _assertSame (@NonNull final String sWhat,
                                   @NonNull final List <String> aFast,
                                   @NonNull final List <String> aCompact)
  {
    if (!aFast.equals (aCompact))
      throw new AssertionError (sWhat + ": the fast and the compact flavour differ\nfast:    " + aFast + "\ncompact: " + aCompact);
  }

  @NonNull
  private static List <String> _parseSax (@NonNull final XMLReader aReader,
                                          @NonNull final EntityResolver aResolver,
                                          final byte @NonNull [] aBytes) throws SAXException
  {
    final SaxEventRecorder aRecorder = new SaxEventRecorder ();
    aReader.setContentHandler (aRecorder);
    aReader.setDTDHandler (aRecorder);
    aReader.setProperty ("http://xml.org/sax/properties/lexical-handler", aRecorder);
    aReader.setProperty ("http://xml.org/sax/properties/declaration-handler", aRecorder);
    aReader.setEntityResolver (aResolver);
    String sOutcome = "ok";
    try
    {
      aReader.parse (_source (aBytes));
    }
    catch (final SAXException | IOException ex)
    {
      sOutcome = _outcome (ex);
    }
    return aRecorder.getEvents (sOutcome);
  }

  @NonNull
  private static XMLReader _permissiveReader (@NonNull final EParserFlavour eFlavour,
                                              final boolean bNamespaceAware,
                                              final boolean bValidating) throws SAXException
  {
    final PhXmlSAXParserFactory aFactory = new PhXmlSAXParserFactory (eFlavour);
    aFactory.setNamespaceAware (bNamespaceAware);
    aFactory.setValidating (bValidating);
    try
    {
      final SAXParser aParser = aFactory.newSAXParser ();
      return aParser.getXMLReader ();
    }
    catch (final ParserConfigurationException ex)
    {
      throw new IllegalStateException (ex);
    }
  }

  private static void _fuzzSax (final byte @NonNull [] aBytes) throws SAXException
  {
    for (final boolean bAllowDoctype : new boolean [] { false, true })
      _assertSame ("SAX, secure preset, DOCTYPE allowed: " + bAllowDoctype,
                   _parseSax (PhXmlSecureSax.newXMLReader (EParserFlavour.FAST, bAllowDoctype), FORBIDDEN_RESOLVER, aBytes),
                   _parseSax (PhXmlSecureSax.newXMLReader (EParserFlavour.COMPACT, bAllowDoctype), FORBIDDEN_RESOLVER, aBytes));
    for (final boolean bNamespaceAware : new boolean [] { false, true })
      for (final boolean bValidating : new boolean [] { false, true })
        _assertSame ("SAX, permissive, namespace aware: " + bNamespaceAware + ", validating: " + bValidating,
                     _parseSax (_permissiveReader (EParserFlavour.FAST, bNamespaceAware, bValidating), EMPTY_RESOLVER, aBytes),
                     _parseSax (_permissiveReader (EParserFlavour.COMPACT, bNamespaceAware, bValidating),
                                EMPTY_RESOLVER,
                                aBytes));
  }

  @NonNull
  private static String _describeStaxEvent (@NonNull final XMLStreamReader aReader, final int nEvent)
  {
    return switch (nEvent)
    {
      case XMLStreamConstants.START_ELEMENT -> {
        final StringBuilder aSB = new StringBuilder ("START_ELEMENT ").append (aReader.getName ())
                                                                      .append (' ')
                                                                      .append (aReader.getPrefix ());
        for (int i = 0; i < aReader.getNamespaceCount (); i++)
          aSB.append (" xmlns:").append (aReader.getNamespacePrefix (i)).append ('=').append (aReader.getNamespaceURI (i));
        for (int i = 0; i < aReader.getAttributeCount (); i++)
          aSB.append (" [")
             .append (aReader.getAttributeName (i))
             .append (' ')
             .append (aReader.getAttributePrefix (i))
             .append (' ')
             .append (aReader.getAttributeType (i))
             .append ('=')
             .append (aReader.getAttributeValue (i))
             .append (']');
        yield aSB.toString ();
      }
      case XMLStreamConstants.END_ELEMENT -> "END_ELEMENT " + aReader.getName ();
      case XMLStreamConstants.CHARACTERS, XMLStreamConstants.SPACE, XMLStreamConstants.CDATA, XMLStreamConstants.COMMENT,
          XMLStreamConstants.DTD ->
        nEvent + " " + aReader.getText ();
      case XMLStreamConstants.ENTITY_REFERENCE -> "ENTITY_REFERENCE " + aReader.getLocalName () + " " + aReader.getText ();
      case XMLStreamConstants.PROCESSING_INSTRUCTION -> "PROCESSING_INSTRUCTION " +
                                                        aReader.getPITarget () +
                                                        " " +
                                                        aReader.getPIData ();
      case XMLStreamConstants.START_DOCUMENT -> "START_DOCUMENT " +
                                                aReader.getVersion () +
                                                " " +
                                                aReader.getCharacterEncodingScheme () +
                                                " " +
                                                aReader.standaloneSet () +
                                                " " +
                                                aReader.isStandalone ();
      default -> Integer.toString (nEvent);
    };
  }

  @NonNull
  private static List <String> _parseStax (@NonNull final XMLInputFactory aFactory, final byte @NonNull [] aBytes)
  {
    final List <String> ret = new ArrayList <> ();
    try
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new ByteArrayInputStream (aBytes));
      ret.add (_describeStaxEvent (aReader, aReader.getEventType ()));
      boolean bLastWasText = false;
      while (aReader.hasNext ())
      {
        final int nEvent = aReader.next ();
        if (nEvent == XMLStreamConstants.CHARACTERS && bLastWasText)
        {
          // adjacent text events are merged, as their chunking is no property of the document
          ret.set (ret.size () - 1, ret.get (ret.size () - 1) + aReader.getText ());
        }
        else
          ret.add (_describeStaxEvent (aReader, nEvent));
        bLastWasText = nEvent == XMLStreamConstants.CHARACTERS;
      }
      aReader.close ();
      ret.add ("outcome ok");
    }
    catch (final XMLStreamException ex)
    {
      ret.add ("outcome " + _outcome (ex));
    }
    return ret;
  }

  private static void _fuzzStax (final byte @NonNull [] aBytes)
  {
    for (final boolean bAllowDoctype : new boolean [] { false, true })
    {
      final XMLInputFactory aFast = PhXmlSecureStax.newXMLInputFactory (EParserFlavour.FAST, bAllowDoctype);
      final XMLInputFactory aCompact = PhXmlSecureStax.newXMLInputFactory (EParserFlavour.COMPACT, bAllowDoctype);
      // a secure factory that resolved anything would have read it from outside
      aFast.setXMLResolver ( (sPublicID, sSystemID, sBaseURI, sNamespace) -> {
        throw new AssertionError ("A secure StAX preset asked for '" + sSystemID + "'");
      });
      aCompact.setXMLResolver (aFast.getXMLResolver ());
      _assertSame ("StAX, secure preset, DOCTYPE allowed: " + bAllowDoctype,
                   _parseStax (aFast, aBytes),
                   _parseStax (aCompact, aBytes));
    }
  }

  /**
   * Writes the tree iteratively (a fuzz input may nest deeply).
   */
  @NonNull
  private static List <String> _describeTree (@NonNull final Document aDoc)
  {
    final List <String> ret = new ArrayList <> ();
    final Deque <Node> aStack = new ArrayDeque <> ();
    aStack.push (aDoc);
    while (!aStack.isEmpty ())
    {
      final Node aNode = aStack.pop ();
      final StringBuilder aSB = new StringBuilder ().append (aNode.getNodeType ())
                                                    .append (' ')
                                                    .append (aNode.getNodeName ())
                                                    .append (" {")
                                                    .append (aNode.getNamespaceURI ())
                                                    .append ('}')
                                                    .append (aNode.getLocalName ())
                                                    .append (" = ")
                                                    .append (aNode.getNodeValue ());
      final NamedNodeMap aAttrs = aNode.getAttributes ();
      if (aAttrs != null && aNode.getNodeType () == Node.ELEMENT_NODE)
      {
        // attribute order is not defined by the DOM
        final TreeSet <String> aSorted = new TreeSet <> ();
        for (int i = 0; i < aAttrs.getLength (); i++)
        {
          final Node aAttr = aAttrs.item (i);
          aSorted.add (aAttr.getNodeName () + " {" + aAttr.getNamespaceURI () + "}" + aAttr.getLocalName () + "=" + aAttr.getNodeValue ());
        }
        aSB.append (' ').append (aSorted);
      }
      ret.add (aSB.toString ());
      // children in document order: pushed last to first
      for (Node aChild = aNode.getLastChild (); aChild != null; aChild = aChild.getPreviousSibling ())
        aStack.push (aChild);
    }
    return ret;
  }

  @NonNull
  private static List <String> _parseDom (@NonNull final DocumentBuilder aBuilder, final byte @NonNull [] aBytes)
  {
    try
    {
      final List <String> ret = _describeTree (aBuilder.parse (new ByteArrayInputStream (aBytes)));
      ret.add ("outcome ok");
      return ret;
    }
    catch (final SAXException | IOException ex)
    {
      return List.of ("outcome " + _outcome (ex));
    }
  }

  @NonNull
  private static DocumentBuilder _secureBuilder (@NonNull final EParserFlavour eFlavour, final boolean bAllowDoctype)
  {
    final DocumentBuilder ret = PhXmlSecureDom.newDocumentBuilder (eFlavour, bAllowDoctype);
    ret.setEntityResolver (FORBIDDEN_RESOLVER);
    return ret;
  }

  @NonNull
  private static DocumentBuilder _permissiveBuilder (@NonNull final EParserFlavour eFlavour) throws ParserConfigurationException
  {
    final DocumentBuilderFactory aFactory = new PhXmlDocumentBuilderFactory (eFlavour);
    aFactory.setNamespaceAware (true);
    final DocumentBuilder ret = aFactory.newDocumentBuilder ();
    ret.setEntityResolver (EMPTY_RESOLVER);
    return ret;
  }

  private static void _fuzzDom (final byte @NonNull [] aBytes) throws ParserConfigurationException
  {
    for (final boolean bAllowDoctype : new boolean [] { false, true })
      _assertSame ("DOM, secure preset, DOCTYPE allowed: " + bAllowDoctype,
                   _parseDom (_secureBuilder (EParserFlavour.FAST, bAllowDoctype), aBytes),
                   _parseDom (_secureBuilder (EParserFlavour.COMPACT, bAllowDoctype), aBytes));
    _assertSame ("DOM, permissive",
                 _parseDom (_permissiveBuilder (EParserFlavour.FAST), aBytes),
                 _parseDom (_permissiveBuilder (EParserFlavour.COMPACT), aBytes));
  }

  /**
   * The fuzz target.
   *
   * @param aBytes
   *        The document, as bytes in any encoding
   * @throws Exception
   *         when setting up a parser fails (never for the input)
   */
  @FuzzTest (maxDuration = "10m")
  @Timeout (value = 10, unit = TimeUnit.SECONDS)
  @DictionaryFile (resourcePath = "xml.dict")
  public void fuzzParsers (final byte [] aBytes) throws Exception
  {
    _fuzzSax (aBytes);
    _fuzzStax (aBytes);
    _fuzzDom (aBytes);
  }
}
