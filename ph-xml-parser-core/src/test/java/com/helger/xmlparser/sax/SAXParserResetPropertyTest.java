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

import java.util.ArrayList;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.parser.EXmlNameRules;
import com.helger.xmlparser.sax.SaxEventRecorder.Result;

/**
 * Property based tests of {@link PhXmlSAXParser#reset()}: JAXP says that after
 * <code>reset ()</code> the parser is in the same state as when
 * {@link SAXParserFactory#newSAXParser()} created it. After any sequence of changes (features,
 * properties, handlers, the JAXP schema language) and a parse, a reset parser must report the
 * features and properties of a new parser of the same factory, have no handlers, and give the
 * same events for a random document.
 *
 * @author Philip Helger
 */
public final class SAXParserResetPropertyTest
{
  private static final String SAX_FEATURE = "http://xml.org/sax/features/";
  private static final String SAX_PROPERTY = "http://xml.org/sax/properties/";
  private static final String LIMIT = "jdk.xml.elementAttributeLimit";

  /** The writable boolean features of the reader */
  private static final String [] FEATURES = { SAX_FEATURE + "namespaces",
                                              SAX_FEATURE + "namespace-prefixes",
                                              SAX_FEATURE + "validation",
                                              SAX_FEATURE + "external-general-entities",
                                              SAX_FEATURE + "external-parameter-entities",
                                              SAX_FEATURE + "lexical-handler/parameter-entities",
                                              SAX_FEATURE + "resolve-dtd-uris",
                                              SAX_FEATURE + "use-entity-resolver2",
                                              SAX_FEATURE + "xmlns-uris",
                                              PhXmlXMLReader.FEATURE_XML11,
                                              XMLConstants.FEATURE_SECURE_PROCESSING,
                                              PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE,
                                              PhXmlXMLReader.FEATURE_LOAD_EXTERNAL_DTD,
                                              PhXmlXMLReader.FEATURE_XINCLUDE,
                                              PhXmlXMLReader.FEATURE_XINCLUDE_FIXUP_BASE_URIS,
                                              PhXmlXMLReader.FEATURE_XINCLUDE_FIXUP_LANGUAGE };
  /** The properties compared by value */
  private static final String [] VALUE_PROPERTIES = { PhXmlXMLReader.PROPERTY_FLAVOUR,
                                                      PhXmlXMLReader.PROPERTY_NAME_RULES,
                                                      LIMIT,
                                                      XMLConstants.ACCESS_EXTERNAL_DTD,
                                                      PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE };
  /** The handler properties, compared by presence */
  private static final String [] HANDLER_PROPERTIES = { SAX_PROPERTY + "lexical-handler",
                                                        SAX_PROPERTY + "declaration-handler" };

  /** The number of kinds of change of {@link #_change(SAXParser, int, int)} */
  private static final int CHANGE_KINDS = FEATURES.length + 10;

  /**
   * Applies one change; changes the reader refuses are ignored.
   *
   * @param aParser
   *        The parser to change
   * @param nKind
   *        The kind of change, 0 to {@link #CHANGE_KINDS} - 1
   * @param nValue
   *        A value from 0 to 3, interpreted by the kind
   */
  private static void _change (@NonNull final SAXParser aParser, final int nKind, final int nValue)
  {
    final boolean bValue = (nValue & 1) != 0;
    final DefaultHandler2 aHandler = new DefaultHandler2 ();
    try
    {
      final XMLReader aReader = aParser.getXMLReader ();
      if (nKind < FEATURES.length)
        aReader.setFeature (FEATURES[nKind], bValue);
      else
        switch (nKind - FEATURES.length)
        {
          case 0 -> aParser.setProperty (PhXmlXMLReader.PROPERTY_FLAVOUR,
                                         bValue ? EParserFlavour.COMPACT : EParserFlavour.FAST);
          case 1 -> aParser.setProperty (PhXmlXMLReader.PROPERTY_NAME_RULES,
                                         bValue ? EXmlNameRules.FOURTH_EDITION : EXmlNameRules.FIFTH_EDITION);
          case 2 -> aParser.setProperty (LIMIT, Integer.valueOf (nValue));
          case 3 -> aParser.setProperty (XMLConstants.ACCESS_EXTERNAL_DTD, bValue ? "" : "file");
          case 4 -> aParser.setProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.W3C_XML_SCHEMA_NS_URI);
          case 5 -> aParser.setProperty (HANDLER_PROPERTIES[nValue & 1], aHandler);
          case 6 -> aReader.setContentHandler (aHandler);
          case 7 -> aReader.setErrorHandler (aHandler);
          case 8 -> aReader.setEntityResolver (aHandler);
          case 9 -> aReader.setDTDHandler (aHandler);
          default -> throw new IllegalStateException ("kind " + nKind);
        }
    }
    catch (final SAXException ex)
    {
      // refused changes are part of the test too: they must not leave a trace either
    }
  }

  /**
   * @return The features, properties and handlers of the parser in a textual form
   */
  @NonNull
  private static List <String> _describe (@NonNull final SAXParser aParser) throws SAXException
  {
    final XMLReader aReader = aParser.getXMLReader ();
    final List <String> ret = new ArrayList <> ();
    for (final String sFeature : FEATURES)
      ret.add (sFeature + "=" + aReader.getFeature (sFeature));
    for (final String sProperty : VALUE_PROPERTIES)
      ret.add (sProperty + "=" + aParser.getProperty (sProperty));
    for (final String sProperty : HANDLER_PROPERTIES)
      ret.add (sProperty + "=" + (aParser.getProperty (sProperty) != null));
    ret.add ("content=" + (aReader.getContentHandler () != null));
    ret.add ("error=" + (aReader.getErrorHandler () != null));
    ret.add ("resolver=" + (aReader.getEntityResolver () != null));
    ret.add ("dtd=" + (aReader.getDTDHandler () != null));
    ret.add ("namespaceAware=" + aParser.isNamespaceAware () + " validating=" + aParser.isValidating ());
    return ret;
  }

  @NonNull
  private static Result _parse (@NonNull final SAXParser aParser, @NonNull final String sXml) throws Exception
  {
    return SaxEventRecorder.run (aParser.getXMLReader (), new InputSource (new NonBlockingStringReader (sXml)), true);
  }

  @Test
  public void testResetGivesTheStateOfANewParser ()
  {
    final IGenerator <String> aDocs = Generators.oneOf (new RandomXmlGenerator (true, true, 3),
                                                        new RandomXmlGenerator (false, true, 3));
    final IGenerator <List <Integer>> aChanges = Generators.lists (Generators.ints (0, CHANGE_KINDS * 4 - 1), 0, 8);
    new PropertyChecker ().forAll (aDocs,
                                   Generators.lists (Generators.booleans (), 3, 3),
                                   Generators.of (EParserFlavour.values ()),
                                   aChanges,
                                   (sXml, aFlags, eFlavour, aChangeList) -> {
                                     final SAXParserFactory aFactory = new PhXmlSAXParserFactory (eFlavour);
                                     aFactory.setNamespaceAware (aFlags.get (0).booleanValue ());
                                     aFactory.setValidating (aFlags.get (1).booleanValue ());
                                     aFactory.setXIncludeAware (aFlags.get (2).booleanValue ());

                                     final SAXParser aParser = aFactory.newSAXParser ();
                                     for (final Integer aChange : aChangeList)
                                       _change (aParser, aChange.intValue () / 4, aChange.intValue () % 4);
                                     // a parse with the changed parser, whatever its outcome
                                     try
                                     {
                                       aParser.getXMLReader ().parse (new InputSource (new NonBlockingStringReader (sXml)));
                                     }
                                     catch (final Exception ex)
                                     {
                                       // not of interest
                                     }
                                     aParser.reset ();

                                     final SAXParser aNew = aFactory.newSAXParser ();
                                     final String sContext = aChangeList + "\n" + sXml;
                                     assertEquals (sContext, _describe (aNew), _describe (aParser));
                                     assertEquals (sContext, _parse (aNew, sXml), _parse (aParser, sXml));
                                     // and again, after a reset following a parse without changes
                                     aParser.reset ();
                                     assertEquals (sContext, _parse (aNew, sXml), _parse (aParser, sXml));
                                   });
  }
}
