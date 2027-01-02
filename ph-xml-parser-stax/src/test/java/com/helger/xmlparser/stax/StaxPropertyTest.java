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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLEventReader;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.events.Attribute;
import javax.xml.stream.events.Characters;
import javax.xml.stream.events.Comment;
import javax.xml.stream.events.EndElement;
import javax.xml.stream.events.EntityReference;
import javax.xml.stream.events.Namespace;
import javax.xml.stream.events.ProcessingInstruction;
import javax.xml.stream.events.StartDocument;
import javax.xml.stream.events.StartElement;
import javax.xml.stream.events.XMLEvent;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyAssume;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.sax.RandomXmlGenerator;

/**
 * Property based tests of the StAX readers: the JDK's StAX implementation
 * (<code>XMLInputFactory.newDefaultFactory ()</code>) is the reference for random well-formed
 * documents, in both flavours, with and without namespaces, coalescing and entity replacement;
 * damaged documents must be accepted or rejected like the JDK does. The documented deviations from
 * the JDK (docs/jdk-differences.md, section StAX) are filtered here - keep both in sync.
 *
 * @author Philip Helger
 */
public final class StaxPropertyTest
{
  private static final IGenerator <String> DOCS_NS = new RandomXmlGenerator (true, false, 4);
  private static final IGenerator <String> DOCS_NS_DTD = new RandomXmlGenerator (true, true, 4);
  private static final IGenerator <String> DOCS_NO_NS = new RandomXmlGenerator (false, true, 4);
  private static final IGenerator <String> DOCS_11_NS_DTD = new RandomXmlGenerator (true, true, 4).setXml11 (true);
  private static final IGenerator <String> DOCS_11_NO_NS = new RandomXmlGenerator (false, true, 4).setXml11 (true);
  private static final IGenerator <EParserFlavour> FLAVOURS = Generators.of (EParserFlavour.values ());

  /**
   * The events of one parse in a textual form, or the error.
   */
  private record Result (@NonNull List <String> events, @Nullable String error)
  {
    boolean isSuccess ()
    {
      return error == null;
    }
  }

  @NonNull
  private static XMLInputFactory _configure (@NonNull final XMLInputFactory aFactory,
                                             final boolean bNamespaces,
                                             final boolean bCoalescing,
                                             final boolean bReplacing)
  {
    aFactory.setProperty (XMLInputFactory.IS_NAMESPACE_AWARE, Boolean.valueOf (bNamespaces));
    aFactory.setProperty (XMLInputFactory.IS_COALESCING, Boolean.valueOf (bCoalescing));
    aFactory.setProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.valueOf (bReplacing));
    return aFactory;
  }

  @NonNull
  private static XMLInputFactory _jdk (final boolean bNamespaces, final boolean bCoalescing, final boolean bReplacing)
  {
    return _configure (XMLInputFactory.newDefaultFactory (), bNamespaces, bCoalescing, bReplacing);
  }

  @NonNull
  private static XMLInputFactory _own (@NonNull final EParserFlavour eFlavour,
                                       final boolean bNamespaces,
                                       final boolean bCoalescing,
                                       final boolean bReplacing)
  {
    return _configure (new PhXmlXMLInputFactory (eFlavour), bNamespaces, bCoalescing, bReplacing);
  }

  /**
   * Without namespace processing the JDK splits attribute names at the colon, ph-xml-parser keeps
   * the qualified name as local name (documented deviation): both are compared as qualified names.
   */
  @NonNull
  private static String _name (@Nullable final String sPrefix,
                               @Nullable final String sURI,
                               @NonNull final String sLocal)
  {
    final String sQName = sPrefix == null || sPrefix.isEmpty () ? sLocal : sPrefix + ":" + sLocal;
    return sURI == null || sURI.isEmpty () ? sQName : "{" + sURI + "}" + sQName;
  }

  /*
   * Attributes defaulted from the DTD are not compared: the JDK reports them only for elements in
   * the replacement text of an entity, ph-xml-parser for all elements (XML 1.0 section 3.3.2;
   * documented deviation). The specified attributes are compared with their types.
   */

  /**
   * Adds an event; adjacent text events of the same kind are merged, as the chunking of text is
   * implementation specific (unless coalescing, where the JDK and ph-xml-parser must agree
   * exactly).
   */
  private static void _add (@NonNull final List <String> aEvents,
                            @NonNull final String sEvent,
                            final boolean bMergeText)
  {
    if (bMergeText && !aEvents.isEmpty ())
    {
      final int nLast = aEvents.size () - 1;
      final String sLast = aEvents.get (nLast);
      for (final String sKind : new String [] { "C:", "CD:", "S:" })
        if (sEvent.startsWith (sKind) && sLast.startsWith (sKind))
        {
          aEvents.set (nLast, sLast + sEvent.substring (sKind.length ()));
          return;
        }
    }
    aEvents.add (sEvent);
  }

  @NonNull
  private static String _describeStreamEvent (@NonNull final XMLStreamReader aReader)
  {
    final StringBuilder aSB = new StringBuilder ();
    switch (aReader.getEventType ())
    {
      case XMLStreamConstants.START_DOCUMENT:
        aSB.append ("SD:")
           .append (aReader.getVersion ())
           .append ('|')
           .append (aReader.getCharacterEncodingScheme ())
           .append ('|')
           .append (aReader.standaloneSet ())
           .append ('|')
           .append (aReader.isStandalone ());
        break;
      case XMLStreamConstants.END_DOCUMENT:
        aSB.append ("ED");
        break;
      case XMLStreamConstants.START_ELEMENT:
        aSB.append ("SE:").append (_name (aReader.getPrefix (), aReader.getNamespaceURI (), aReader.getLocalName ()));
        for (int i = 0; i < aReader.getNamespaceCount (); i++)
          aSB.append (" ns(")
             .append (aReader.getNamespacePrefix (i))
             .append ('=')
             .append (aReader.getNamespaceURI (i))
             .append (')');
        for (int i = 0; i < aReader.getAttributeCount (); i++)
          // the JDK also reports the namespace declarations of an XML 1.1 document as attributes in
          // the xmlns namespace (ph-xml-parser never does with namespace processing)
          if (aReader.isAttributeSpecified (i) && !XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals (aReader.getAttributeNamespace (i)))
            aSB.append (' ')
               .append (_name (aReader.getAttributePrefix (i),
                               aReader.getAttributeNamespace (i),
                               aReader.getAttributeLocalName (i)))
               .append ("='")
               .append (aReader.getAttributeValue (i))
               .append ("' ")
               .append (aReader.getAttributeType (i));
        break;
      case XMLStreamConstants.END_ELEMENT:
        aSB.append ("EE:").append (_name (aReader.getPrefix (), aReader.getNamespaceURI (), aReader.getLocalName ()));
        for (int i = 0; i < aReader.getNamespaceCount (); i++)
          aSB.append (" ns(")
             .append (aReader.getNamespacePrefix (i))
             .append ('=')
             .append (aReader.getNamespaceURI (i))
             .append (')');
        break;
      case XMLStreamConstants.CHARACTERS:
        // the text through the zero copy accessors
        aSB.append ("C:").append (aReader.getTextCharacters (), aReader.getTextStart (), aReader.getTextLength ());
        break;
      case XMLStreamConstants.SPACE:
        aSB.append ("S:").append (aReader.getText ());
        break;
      case XMLStreamConstants.CDATA:
        aSB.append ("CD:").append (aReader.getText ());
        break;
      case XMLStreamConstants.COMMENT:
        aSB.append ("CO:").append (aReader.getText ());
        break;
      case XMLStreamConstants.PROCESSING_INSTRUCTION:
        aSB.append ("PI:").append (aReader.getPITarget ()).append ('|').append (aReader.getPIData ());
        break;
      case XMLStreamConstants.ENTITY_REFERENCE:
        aSB.append ("ER:").append (aReader.getLocalName ()).append ('=').append (aReader.getText ());
        break;
      case XMLStreamConstants.DTD:
        // only the presence: the text differs in documented cases
        aSB.append ("DTD");
        break;
      default:
        aSB.append ('?').append (aReader.getEventType ());
    }
    return aSB.toString ();
  }

  @NonNull
  private static Result _recordStream (@NonNull final XMLInputFactory aFactory,
                                       @NonNull final String sXml,
                                       final boolean bMergeText)
  {
    final List <String> aEvents = new ArrayList <> ();
    try
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader (sXml));
      try
      {
        _add (aEvents, _describeStreamEvent (aReader), bMergeText);
        while (aReader.hasNext ())
        {
          aReader.next ();
          _add (aEvents, _describeStreamEvent (aReader), bMergeText);
        }
      }
      finally
      {
        aReader.close ();
      }
      return new Result (aEvents, null);
    }
    catch (final XMLStreamException ex)
    {
      return new Result (aEvents, ex.getMessage ());
    }
  }

  @NonNull
  private static String _describeEvent (@NonNull final XMLEvent aEvent)
  {
    final StringBuilder aSB = new StringBuilder ();
    if (aEvent.isStartDocument ())
    {
      final StartDocument aSD = (StartDocument) aEvent;
      aSB.append ("SD:")
         .append (aSD.getVersion ())
         .append ('|')
         .append (aSD.encodingSet ())
         .append ('|')
         .append (aSD.standaloneSet ())
         .append ('|')
         .append (aSD.isStandalone ());
    }
    else
      if (aEvent.isEndDocument ())
        aSB.append ("ED");
      else
        if (aEvent.isStartElement ())
        {
          final StartElement aSE = aEvent.asStartElement ();
          final QName aName = aSE.getName ();
          aSB.append ("SE:").append (_name (aName.getPrefix (), aName.getNamespaceURI (), aName.getLocalPart ()));
          final Iterator <Namespace> itNS = aSE.getNamespaces ();
          while (itNS.hasNext ())
          {
            final Namespace aNS = itNS.next ();
            aSB.append (" ns(").append (aNS.getPrefix ()).append ('=').append (aNS.getNamespaceURI ()).append (')');
          }
          // the order of attributes has no meaning (the JDK's events keep them in a hash map)
          final List <String> aAttrs = new ArrayList <> ();
          final Iterator <Attribute> itAttr = aSE.getAttributes ();
          while (itAttr.hasNext ())
          {
            final Attribute aAttr = itAttr.next ();
            final QName aAttrName = aAttr.getName ();
            if (aAttr.isSpecified ())
              aAttrs.add (_name (aAttrName.getPrefix (), aAttrName.getNamespaceURI (), aAttrName.getLocalPart ()) +
                          "='" +
                          aAttr.getValue () +
                          "' " +
                          aAttr.getDTDType ());
          }
          aAttrs.sort (null);
          for (final String sAttr : aAttrs)
            aSB.append (' ').append (sAttr);
        }
        else
          if (aEvent.isEndElement ())
          {
            final EndElement aEE = aEvent.asEndElement ();
            final QName aName = aEE.getName ();
            aSB.append ("EE:").append (_name (aName.getPrefix (), aName.getNamespaceURI (), aName.getLocalPart ()));
            final Iterator <Namespace> itNS = aEE.getNamespaces ();
            while (itNS.hasNext ())
            {
              final Namespace aNS = itNS.next ();
              aSB.append (" ns(").append (aNS.getPrefix ()).append ('=').append (aNS.getNamespaceURI ()).append (')');
            }
          }
          else
            if (aEvent.isCharacters ())
            {
              final Characters aC = aEvent.asCharacters ();
              aSB.append (aC.isCData () ? "CD:" : aC.isIgnorableWhiteSpace () ? "S:" : "C:").append (aC.getData ());
            }
            else
              if (aEvent instanceof final Comment aComment)
                aSB.append ("CO:").append (aComment.getText ());
              else
                if (aEvent.isProcessingInstruction ())
                {
                  final ProcessingInstruction aPI = (ProcessingInstruction) aEvent;
                  aSB.append ("PI:").append (aPI.getTarget ()).append ('|').append (aPI.getData ());
                }
                else
                  if (aEvent.isEntityReference ())
                  {
                    final EntityReference aER = (EntityReference) aEvent;
                    aSB.append ("ER:")
                       .append (aER.getName ())
                       .append ('=')
                       .append (aER.getDeclaration () == null ? null : aER.getDeclaration ().getReplacementText ());
                  }
                  else
                    if (aEvent.getEventType () == XMLStreamConstants.DTD)
                      aSB.append ("DTD");
                    else
                      aSB.append ('?').append (aEvent.getEventType ());
    return aSB.toString ();
  }

  @NonNull
  private static Result _recordEvents (@NonNull final XMLInputFactory aFactory, @NonNull final String sXml)
  {
    final List <String> aEvents = new ArrayList <> ();
    try
    {
      final XMLEventReader aReader = aFactory.createXMLEventReader (new NonBlockingStringReader (sXml));
      try
      {
        while (aReader.hasNext ())
          _add (aEvents, _describeEvent (aReader.nextEvent ()), true);
      }
      finally
      {
        aReader.close ();
      }
      return new Result (aEvents, null);
    }
    catch (final XMLStreamException ex)
    {
      return new Result (aEvents, ex.getMessage ());
    }
  }

  private static void _assertSameEvents (@NonNull final String sContext,
                                         @NonNull final Result aJdk,
                                         @NonNull final Result aOwn)
  {
    assertTrue ("JDK rejected the generated document: " + aJdk.error () + "\n" + sContext, aJdk.isSuccess ());
    assertTrue ("ph-xml-parser rejected the document: " + aOwn.error () + "\n" + sContext, aOwn.isSuccess ());
    assertEquals (sContext, String.join ("\n", aJdk.events ()), String.join ("\n", aOwn.events ()));
  }

  private static void _assertStreamSameAsJdk (@NonNull final String sXml,
                                              @NonNull final EParserFlavour eFlavour,
                                              final boolean bNamespaces,
                                              final boolean bCoalescing,
                                              final boolean bReplacing)
  {
    final String sContext = eFlavour +
                            (bNamespaces ? " namespaces" : "") +
                            (bCoalescing ? " coalescing" : "") +
                            (bReplacing ? " replacing" : "") +
                            "\n" +
                            sXml;
    // when coalescing, the text events must match exactly
    final Result aJdk = _recordStream (_jdk (bNamespaces, bCoalescing, bReplacing), sXml, !bCoalescing);
    final Result aOwn = _recordStream (_own (eFlavour, bNamespaces, bCoalescing, bReplacing), sXml, !bCoalescing);
    _assertSameEvents (sContext, aJdk, aOwn);
  }

  @Test
  public void testSameStreamEventsAsJdkWithNamespaces ()
  {
    new PropertyChecker ().forAll (DOCS_NS,
                                   FLAVOURS,
                                   Generators.booleans (),
                                   Generators.booleans (),
                                   (sXml, eFlavour, aCoalescing, aReplacing) -> _assertStreamSameAsJdk (sXml,
                                                                                                        eFlavour,
                                                                                                        true,
                                                                                                        aCoalescing.booleanValue (),
                                                                                                        aReplacing.booleanValue ()));
  }

  @Test
  public void testSameStreamEventsAsJdkWithDtd ()
  {
    new PropertyChecker ().forAll (DOCS_NS_DTD,
                                   FLAVOURS,
                                   Generators.booleans (),
                                   Generators.booleans (),
                                   (sXml, eFlavour, aCoalescing, aReplacing) -> _assertStreamSameAsJdk (sXml,
                                                                                                        eFlavour,
                                                                                                        true,
                                                                                                        aCoalescing.booleanValue (),
                                                                                                        aReplacing.booleanValue ()));
  }

  @Test
  public void testSameStreamEventsAsJdkWithoutNamespaces ()
  {
    new PropertyChecker ().forAll (DOCS_NO_NS,
                                   FLAVOURS,
                                   Generators.booleans (),
                                   Generators.booleans (),
                                   (sXml, eFlavour, aCoalescing, aReplacing) -> _assertStreamSameAsJdk (sXml,
                                                                                                        eFlavour,
                                                                                                        false,
                                                                                                        aCoalescing.booleanValue (),
                                                                                                        aReplacing.booleanValue ()));
  }

  @Test
  public void testSameStreamEventsAsJdkXml11 ()
  {
    // the JDK reports neither the encoding nor the standalone declaration of an XML 1.1 document,
    // and it processes namespaces in an XML 1.1 document even when namespace awareness is off (the
    // prefix m of the documents without namespaces is never bound)
    new PropertyChecker ().forAll (DOCS_11_NS_DTD,
                                   FLAVOURS,
                                   Generators.booleans (),
                                   Generators.booleans (),
                                   (sXml, eFlavour, aCoalescing, aReplacing) -> {
                                     PropertyAssume.that (!sXml.contains ("standalone="));
                                     _assertStreamSameAsJdk (sXml,
                                                             eFlavour,
                                                             true,
                                                             aCoalescing.booleanValue (),
                                                             aReplacing.booleanValue ());
                                   });
    new PropertyChecker ().forAll (DOCS_11_NO_NS,
                                   FLAVOURS,
                                   Generators.booleans (),
                                   Generators.booleans (),
                                   (sXml, eFlavour, aCoalescing, aReplacing) -> {
                                     PropertyAssume.that (!sXml.contains ("standalone=") && !sXml.contains ("m:"));
                                     _assertStreamSameAsJdk (sXml,
                                                             eFlavour,
                                                             false,
                                                             aCoalescing.booleanValue (),
                                                             aReplacing.booleanValue ());
                                   });
  }

  @Test
  public void testSameEventReaderEventsAsJdk ()
  {
    new PropertyChecker ().forAll (DOCS_NS_DTD,
                                   FLAVOURS,
                                   Generators.booleans (),
                                   Generators.booleans (),
                                   (sXml, eFlavour, aCoalescing, aReplacing) -> {
                                     final boolean bCoalescing = aCoalescing.booleanValue ();
                                     final boolean bReplacing = aReplacing.booleanValue ();
                                     final String sContext = eFlavour +
                                                             (bCoalescing ? " coalescing" : "") +
                                                             (bReplacing ? " replacing" : "") +
                                                             "\n" +
                                                             sXml;
                                     _assertSameEvents (sContext,
                                                        _recordEvents (_jdk (true, bCoalescing, bReplacing), sXml),
                                                        _recordEvents (_own (eFlavour, true, bCoalescing, bReplacing),
                                                                       sXml));
                                   });
  }

  /**
   * Messages of ph-xml-parser for errors that the JDK parser does not detect (JDK leniencies,
   * documented in docs/jdk-differences.md, as in SaxPropertyTest).
   */
  private static final String [] JDK_LENIENCIES = { "White space is required before the attribute name in the attribute-list declaration",
                                                    // a name with a leading colon in namespace mode
                                                    "The attribute name ':",
                                                    "The element name ':",
                                                    // colons in PI targets, entity and notation
                                                    // names
                                                    "The processing instruction target '",
                                                    "The entity name '",
                                                    "The notation name '" };

  private static boolean _isKnownJdkLeniency (@NonNull final String sOwnError)
  {
    for (final String s : JDK_LENIENCIES)
      if (sOwnError.contains (s))
        return true;
    return false;
  }

  /**
   * The JDK's StAX reader does not add DTD default attributes outside entity replacement text, so
   * it does not see namespace errors of a defaulted attribute (an unbound prefix, a name that is no
   * qualified name). Documented deviation; the JDK's SAX parser rejects them like ph-xml-parser.
   */
  private static boolean _isNamespaceErrorOfDefaultedAttribute (@NonNull final String sOwnError,
                                                                @NonNull final String sDoc)
  {
    String sAttrName = null;
    for (final String sStart : new String [] { "for attribute '", "The attribute name '" })
    {
      final int nStart = sOwnError.indexOf (sStart);
      if (nStart >= 0)
      {
        final int nEnd = sOwnError.indexOf ('\'', nStart + sStart.length ());
        if (nEnd > nStart)
          sAttrName = sOwnError.substring (nStart + sStart.length (), nEnd);
        break;
      }
    }
    if (sAttrName == null ||
        !(sOwnError.contains ("is not bound") || sOwnError.contains ("is not a valid qualified name")))
      return false;
    final int nAttList = sDoc.indexOf ("<!ATTLIST");
    return nAttList >= 0 && sDoc.indexOf (" " + sAttrName + " ", nAttList) >= 0;
  }

  @Test
  public void testDamagedDocumentsAreRejectedLikeJdk ()
  {
    final IGenerator <byte []> aValid = new RandomXmlGenerator (true, true, 3).setParameterEntities (false)
                                                                              .map (s -> s.getBytes (StandardCharsets.UTF_8));
    new PropertyChecker ().setTries (1000)
                          .forAll (Generators.mutatedByteArrays (aValid), FLAVOURS, (aBytes, eFlavour) -> {
                            final List <String> aOwnEvents = new ArrayList <> ();
                            String sOwnError = null;
                            try
                            {
                              final XMLStreamReader aReader = _own (eFlavour, true, true, true).createXMLStreamReader (
                                                                                                                       new NonBlockingByteArrayInputStream (aBytes));
                              _add (aOwnEvents, _describeStreamEvent (aReader), false);
                              while (aReader.hasNext ())
                              {
                                aReader.next ();
                                _add (aOwnEvents, _describeStreamEvent (aReader), false);
                              }
                              aReader.close ();
                            }
                            catch (final XMLStreamException ex)
                            {
                              sOwnError = ex.getMessage ();
                            }
                            catch (final RuntimeException ex)
                            {
                              throw new AssertionError ("Unexpected exception for " +
                                                        new String (aBytes, StandardCharsets.ISO_8859_1),
                                                        ex);
                            }
                            final List <String> aJdkEvents = new ArrayList <> ();
                            String sJdkError = null;
                            try
                            {
                              final XMLStreamReader aReader = _jdk (true, true, true).createXMLStreamReader (
                                                                                                             new NonBlockingByteArrayInputStream (aBytes));
                              _add (aJdkEvents, _describeStreamEvent (aReader), false);
                              while (aReader.hasNext ())
                              {
                                aReader.next ();
                                _add (aJdkEvents, _describeStreamEvent (aReader), false);
                              }
                              aReader.close ();
                            }
                            catch (final XMLStreamException ex)
                            {
                              sJdkError = ex.getMessage ();
                            }
                            catch (final RuntimeException ex)
                            {
                              // the JDK parser has its own problems - not the subject of this test
                              PropertyAssume.that (false);
                              return;
                            }
                            final String sDoc = new String (aBytes, StandardCharsets.UTF_8);
                            PropertyAssume.that (!(sJdkError == null &&
                                                   sOwnError != null &&
                                                   _isKnownJdkLeniency (sOwnError)));
                            PropertyAssume.that (!(sJdkError == null &&
                                                   sOwnError != null &&
                                                   _isNamespaceErrorOfDefaultedAttribute (sOwnError, sDoc)));
                            PropertyAssume.that (sDoc.codePoints ().allMatch (RandomXmlGenerator::isKnownCodePoint));
                            // XML 1.0 5th edition: a version 1.x other than 1.0 is processed as
                            // 1.0; the JDK rejects it
                            PropertyAssume.that (!(sOwnError == null &&
                                                   sJdkError != null &&
                                                   sDoc.startsWith ("<?xml version=") &&
                                                   !sDoc.startsWith ("<?xml version=\"1.0\"") &&
                                                   !sDoc.startsWith ("<?xml version='1.0'")));
                            assertTrue ("Acceptance differs (JDK: " +
                                        sJdkError +
                                        ", ph-xml-parser: " +
                                        sOwnError +
                                        ") for\n" +
                                        sDoc,
                                        (sJdkError == null) == (sOwnError == null));
                            if (sJdkError == null)
                              assertEquals (sDoc, String.join ("\n", aJdkEvents), String.join ("\n", aOwnEvents));
                          });
  }

  /**
   * @return the result without the events of empty character data (an empty CDATA section read
   *         with coalescing), which have no written form, and with version 1.0 for a start
   *         document without version
   */
  @NonNull
  private static Result _withoutEmptyCharacters (@NonNull final Result aResult)
  {
    final List <String> aEvents = new ArrayList <> (aResult.events ());
    aEvents.removeIf ("C:"::equals);
    // a start document without an XML declaration is written with version 1.0, as by the JDK
    if (!aEvents.isEmpty () && aEvents.get (0).startsWith ("SD:null|"))
      aEvents.set (0, "SD:1.0|" + aEvents.get (0).substring ("SD:null|".length ()));
    return new Result (aEvents, aResult.error ());
  }

  /**
   * Writes every event of a document with {@link XMLEvent#writeAsEncodedUnicode} (StAX: "the
   * serialized form of this event as XML 1.0 ... containing the encoded text") and reads the result
   * again: the events must be the same.
   */
  @Test
  public void testWriteAsEncodedUnicodeRoundTrip ()
  {
    new PropertyChecker ().forAll (DOCS_NS_DTD, FLAVOURS, Generators.booleans (), (sXml, eFlavour, aCoalescing) -> {
      final boolean bCoalescing = aCoalescing.booleanValue ();
      final XMLInputFactory aFactory = _own (eFlavour, true, bCoalescing, true);
      final StringWriter aSW = new StringWriter ();
      try
      {
        final XMLEventReader aReader = aFactory.createXMLEventReader (new NonBlockingStringReader (sXml));
        while (aReader.hasNext ())
          aReader.nextEvent ().writeAsEncodedUnicode (aSW);
        aReader.close ();
      }
      catch (final XMLStreamException ex)
      {
        throw new AssertionError ("Failed to read\n" + sXml, ex);
      }
      final String sWritten = aSW.toString ();
      final String sContext = eFlavour + (bCoalescing ? " coalescing" : "") + "\n" + sXml + "\nwritten as\n" + sWritten;
      _assertSameEvents (sContext,
                         _withoutEmptyCharacters (_recordEvents (aFactory, sXml)),
                         _withoutEmptyCharacters (_recordEvents (aFactory, sWritten)));
    });
  }
}
