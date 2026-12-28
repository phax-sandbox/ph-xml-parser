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

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.sax.PhXmlXMLReader;

/**
 * Property based test of the attribute value normalisation for declared attribute types. The
 * reference is XML 1.0 section 3.3.3, computed per fragment while the document is generated: a
 * literal white space character (after line end normalisation) becomes a space, a character
 * reference gives its character unchanged, an entity reference gives the normalised replacement
 * text of the entity; then, for every type other than CDATA, leading and trailing spaces (#x20
 * only) are removed and sequences of spaces are collapsed into one. A tab, line feed or carriage
 * return from a character reference is therefore kept, a space from a character reference is
 * collapsed. Default values from the attribute-list declaration are normalised the same way
 * (section 3.3.2). The documents are read with tiny buffers and in small chunks.
 *
 * @author Philip Helger
 */
public final class AttributeNormalisationPropertyTest
{
  /** A generated document with its expected attributes and the parser parameters */
  private static final class NormSample
  {
    private final String m_sXml;
    private final Map <String, String> m_aExpected;
    private final EParserFlavour m_eFlavour;
    private final int m_nBufferSize;
    private final int m_nChunk;
    private final boolean m_bValidating;

    NormSample (@NonNull final String sXml,
                @NonNull final Map <String, String> aExpected,
                @NonNull final EParserFlavour eFlavour,
                final int nBufferSize,
                final int nChunk,
                final boolean bValidating)
    {
      m_sXml = sXml;
      m_aExpected = aExpected;
      m_eFlavour = eFlavour;
      m_nBufferSize = nBufferSize;
      m_nChunk = nChunk;
      m_bValidating = bValidating;
    }

    @Override
    public String toString ()
    {
      return m_eFlavour +
             ", buffer " +
             m_nBufferSize +
             ", chunk " +
             m_nChunk +
             (m_bValidating ? ", validating" : "") +
             ": " +
             m_sXml.replace ("\r", "\\r").replace ("\n", "\\n").replace ("\t", "\\t");
    }
  }

  /** Records the attributes of the root element */
  private static final class AttrRecorder extends DefaultHandler
  {
    private Map <String, String> m_aAttrs;

    @Override
    public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
    {
      if (m_aAttrs == null)
      {
        m_aAttrs = new TreeMap <> ();
        for (int i = 0; i < aAttrs.getLength (); i++)
          m_aAttrs.put (aAttrs.getQName (i), aAttrs.getValue (i));
      }
    }

    @Override
    public void fatalError (final SAXParseException ex) throws SAXException
    {
      throw ex;
    }
  }

  /** Entities for attribute values: the literal of the declaration */
  private static final String ENTITY_DECLS = "<!ENTITY ws \" &#9;&#10; \">\n" +
                                             "<!ENTITY tab \"&#38;#9;\">\n" +
                                             "<!ENTITY sp \"&#38;#32;\">\n" +
                                             "<!ENTITY tok \" c  d \">\n" +
                                             "<!ENTITY nest \"&ws;x&tab;\">\n" +
                                             "<!NOTATION n1 SYSTEM \"n1\">\n" +
                                             "<!NOTATION n2 SYSTEM \"n2\">\n" +
                                             "<!ENTITY u1 SYSTEM \"u1\" NDATA n1>\n";

  /**
   * Fragments of attribute values: the literal as written and the result of the CDATA
   * normalisation of section 3.3.3. The replacement text of "ws" contains a tab and a line feed
   * from character references in its literal, which are white space characters when the entity is
   * included, so they become spaces.
   */
  private static final String [] [] FRAGMENTS = { { "a", "a" },
                                                  { "b1", "b1" },
                                                  { "é", "é" },
                                                  { "x.y", "x.y" },
                                                  { "中", "中" },
                                                  { " ", " " },
                                                  { "  ", "  " },
                                                  { "\t", " " },
                                                  { "\n", " " },
                                                  { "\r\n", " " },
                                                  { "\ra", " a" },
                                                  { "&#32;", " " },
                                                  { "&#x20;", " " },
                                                  { "&#9;", "\t" },
                                                  { "&#10;", "\n" },
                                                  { "&#13;", "\r" },
                                                  { "&#xA0;", " " },
                                                  { "&ws;", "    " },
                                                  { "&tab;", "\t" },
                                                  { "&sp;", " " },
                                                  { "&tok;", " c  d " },
                                                  { "&nest;", "    x\t" },
                                                  { "&amp;", "&" },
                                                  { "&lt;", "<" } };

  /** The declared types; the first is CDATA, which is not normalised further */
  private static final String [] TYPES = { "CDATA",
                                           "ID",
                                           "IDREF",
                                           "IDREFS",
                                           "ENTITY",
                                           "ENTITIES",
                                           "NMTOKEN",
                                           "NMTOKENS",
                                           "NOTATION (n1|n2)",
                                           "(a|b1|x.y)" };

  /**
   * @return The value with leading and trailing #x20 removed and sequences of #x20 replaced by one
   */
  @NonNull
  private static String _collapse (@NonNull final String s)
  {
    final StringBuilder aSB = new StringBuilder ();
    boolean bPending = false;
    for (int i = 0; i < s.length (); i++)
    {
      final char c = s.charAt (i);
      if (c == ' ')
        bPending = aSB.length () > 0;
      else
      {
        if (bPending)
          aSB.append (' ');
        bPending = false;
        aSB.append (c);
      }
    }
    return aSB.toString ();
  }

  /**
   * @return A pair of the literal and its normalised value for the type
   */
  private static String @NonNull [] _value (@NonNull final ChoiceSequence aCS, final boolean bCData)
  {
    final List <String []> aFrags = Generators.lists (Generators.of (FRAGMENTS), 0, 12).generate (aCS);
    final StringBuilder aLiteral = new StringBuilder ();
    final StringBuilder aNorm = new StringBuilder ();
    for (final String [] aFrag : aFrags)
    {
      aLiteral.append (aFrag[0]);
      aNorm.append (aFrag[1]);
    }
    return new String [] { aLiteral.toString (), bCData ? aNorm.toString () : _collapse (aNorm.toString ()) };
  }

  @NonNull
  private static NormSample _doc (@NonNull final ChoiceSequence aCS)
  {
    final StringBuilder aAttList = new StringBuilder ("<!ATTLIST r");
    final StringBuilder aStartTag = new StringBuilder ("<r");
    final Map <String, String> aExpected = new TreeMap <> ();
    final int nAttrs = Generators.ints (1, 5).generate (aCS).intValue ();
    for (int i = 0; i < nAttrs; i++)
    {
      final String sName = "a" + i;
      final String sType = Generators.of (TYPES).generate (aCS);
      final boolean bCData = sType.equals ("CDATA");
      aAttList.append ("\n  ").append (sName).append (' ').append (sType);
      String [] aDefault = null;
      if (Generators.booleans ().generate (aCS).booleanValue ())
      {
        aDefault = _value (aCS, bCData);
        aAttList.append (" \"").append (aDefault[0]).append ('"');
      }
      else
        aAttList.append (" #IMPLIED");
      if (Generators.booleans ().generate (aCS).booleanValue ())
      {
        final String [] aValue = _value (aCS, bCData);
        aStartTag.append (' ').append (sName).append ("=\"").append (aValue[0]).append ('"');
        aExpected.put (sName, aValue[1]);
      }
      else
        if (aDefault != null)
          aExpected.put (sName, aDefault[1]);
    }
    final String sXml = "<!DOCTYPE r [\n" + ENTITY_DECLS + aAttList + ">\n]>\n" + aStartTag + "/>";
    return new NormSample (sXml,
                           aExpected,
                           Generators.of (EParserFlavour.values ()).generate (aCS),
                           Generators.ints (1, 16).generate (aCS).intValue (),
                           Generators.ints (1, 7).generate (aCS).intValue (),
                           Generators.booleans ().generate (aCS).booleanValue ());
  }

  @Test
  public void testTokenizedAttributeValues ()
  {
    new PropertyChecker ().setTries (1000).forAll (AttributeNormalisationPropertyTest::_doc, aSample -> {
      final PhXmlXMLReader aReader = new PhXmlXMLReader (aSample.m_eFlavour);
      aReader.getSettings ().setCharBufferSize (aSample.m_nBufferSize).setValidating (aSample.m_bValidating);
      final AttrRecorder aRecorder = new AttrRecorder ();
      aReader.setContentHandler (aRecorder);
      // validity errors (e.g. undeclared IDREF targets) are ignored, fatal errors are thrown
      aReader.setErrorHandler (aRecorder);
      aReader.parse (new InputSource (new ScannerTestHelper.ChunkedReader (new NonBlockingStringReader (aSample.m_sXml),
                                                                           aSample.m_nChunk)));
      assertEquals (aSample.m_aExpected, aRecorder.m_aAttrs);
    });
  }
}
