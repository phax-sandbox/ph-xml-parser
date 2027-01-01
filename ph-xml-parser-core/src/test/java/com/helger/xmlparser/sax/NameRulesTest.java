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
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.base.string.StringHex;
import com.helger.base.wrapper.Wrapper;
import com.helger.xmlparser.parser.EXmlNameRules;
import com.helger.xmlparser.parser.XmlChars;

/**
 * Tests of the name rules ({@link PhXmlXMLReader#PROPERTY_NAME_RULES}): the fourth edition rules
 * accept exactly the names the JDK parser accepts, the fifth edition rules stay the default.
 *
 * @author Philip Helger
 */
public final class NameRulesTest
{
  private static final String NAME_RULES = PhXmlXMLReader.PROPERTY_NAME_RULES;

  @NonNull
  private static SAXParser _createJdkParser (final boolean bNamespaceAware) throws ParserConfigurationException,
                                                                                  SAXException
  {
    final SAXParserFactory aFactory = SAXParserFactory.newDefaultInstance ();
    aFactory.setNamespaceAware (bNamespaceAware);
    return aFactory.newSAXParser ();
  }

  @NonNull
  private static PhXmlXMLReader _createReader (final boolean bNamespaceAware,
                                               @NonNull final EXmlNameRules eRules) throws SAXException
  {
    final PhXmlXMLReader ret = new PhXmlXMLReader ();
    ret.setFeature ("http://xml.org/sax/features/namespaces", bNamespaceAware);
    ret.setProperty (NAME_RULES, eRules);
    return ret;
  }

  private static boolean _isAcceptedByJdk (@NonNull final SAXParser aParser, @NonNull final String sXml)
  {
    try
    {
      aParser.reset ();
      aParser.parse (new InputSource (new NonBlockingStringReader (sXml)), new DefaultHandler ());
      return true;
    }
    catch (final SAXException | IOException ex)
    {
      return false;
    }
  }

  private static boolean _isAccepted (@NonNull final PhXmlXMLReader aReader, @NonNull final String sXml)
  {
    try
    {
      aReader.parse (new InputSource (new NonBlockingStringReader (sXml)));
      return true;
    }
    catch (final SAXException | IOException ex)
    {
      return false;
    }
  }

  /**
   * Compares the acceptance of names with the character as name start, in a name, and (with
   * namespaces) as the start of a local part.
   */
  private static void _assertSameAsJdk (final int nCodePoint,
                                        final boolean bNamespaceAware,
                                        @NonNull final SAXParser aJdk,
                                        @NonNull final PhXmlXMLReader aOwn)
  {
    final String s = Character.toString (nCodePoint);
    final String [] aDocs = bNamespaceAware ? new String [] { "<" + s + "/>",
                                                              "<a" + s + "/>",
                                                              "<p:" + s + " xmlns:p='u'/>" }
                                            : new String [] { "<" + s + "/>", "<a" + s + "/>" };
    for (final String sDoc : aDocs)
    {
      final boolean bJdk = _isAcceptedByJdk (aJdk, sDoc);
      if (bJdk != _isAccepted (aOwn, sDoc))
        fail ("U+" +
              StringHex.getHexStringLeadingZero (nCodePoint, 4) +
              (bNamespaceAware ? " with" : " without") +
              " namespaces: the JDK " +
              (bJdk ? "accepts" : "rejects") +
              " " +
              sDoc);
    }
  }

  private static boolean _isCheckedCodePoint (final int c)
  {
    return XmlChars.isXmlChar (c) && (c < Character.MIN_SURROGATE || c > Character.MAX_SURROGATE);
  }

  @Test
  public void testFourthEditionMatchesJdkOnTheBmp () throws Exception
  {
    for (final boolean bNamespaceAware : new boolean [] { false, true })
    {
      final SAXParser aJdk = _createJdkParser (bNamespaceAware);
      final PhXmlXMLReader aOwn = _createReader (bNamespaceAware, EXmlNameRules.FOURTH_EDITION);
      // ASCII is the same under both rules and covered by the other tests
      for (int c = 0x80; c < 0x10000; c++)
        if (_isCheckedCodePoint (c))
          _assertSameAsJdk (c, bNamespaceAware, aJdk, aOwn);
    }
  }

  @Test
  public void testFourthEditionMatchesJdkOnSupplementaryCharacters () throws Exception
  {
    for (final boolean bNamespaceAware : new boolean [] { false, true })
    {
      final SAXParser aJdk = _createJdkParser (bNamespaceAware);
      final PhXmlXMLReader aOwn = _createReader (bNamespaceAware, EXmlNameRules.FOURTH_EDITION);
      // A sample of every plane, including the borders of the fifth edition range
      for (int c = 0x10000; c <= 0x10FFFF; c += 0x3FF)
        _assertSameAsJdk (c, bNamespaceAware, aJdk, aOwn);
      for (final int c : new int [] { 0x1F600, 0xEFFFF, 0xF0000, 0x10FFFF })
        _assertSameAsJdk (c, bNamespaceAware, aJdk, aOwn);
    }
  }

  @Test
  public void testFifthEditionIsTheDefault () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    assertSame (EXmlNameRules.FIFTH_EDITION, aReader.getProperty (NAME_RULES));
    assertSame (EXmlNameRules.FIFTH_EDITION, aReader.getSettings ().getNameRules ());
    // Supplementary and fifth edition only characters (U+2070) in names
    for (final String sDoc : new String [] { "<\uD83D\uDE00/>", "<\u2070/>", "<p:\u0660 xmlns:p='u'/>" })
    {
      assertTrue (sDoc, _isAccepted (aReader, sDoc));
      assertFalse (sDoc, _isAccepted (_createReader (true, EXmlNameRules.FOURTH_EDITION), sDoc));
    }
  }

  @Test
  public void testOtherNames () throws Exception
  {
    // Attribute, PI target, entity and notation names, parameter entity references in the DTD
    final String [] aDocs = { "<r \u2070='1'/>",
                              "<?\u2070 x?><r/>",
                              "<!DOCTYPE r [<!ENTITY \u2070 'v'>]><r/>",
                              "<!DOCTYPE r [<!NOTATION \u2070 SYSTEM 'n'>]><r/>",
                              "<!DOCTYPE \u2070><\u2070/>" };
    for (final String sDoc : aDocs)
    {
      assertTrue (sDoc, _isAccepted (_createReader (true, EXmlNameRules.FIFTH_EDITION), sDoc));
      assertFalse (sDoc, _isAccepted (_createReader (true, EXmlNameRules.FOURTH_EDITION), sDoc));
      assertFalse (sDoc, _isAcceptedByJdk (_createJdkParser (true), sDoc));
    }
  }

  private static int _countValidityErrors (@NonNull final EXmlNameRules eRules,
                                           @NonNull final String sXml) throws Exception
  {
    final PhXmlXMLReader aReader = _createReader (true, eRules);
    aReader.setFeature ("http://xml.org/sax/features/validation", true);
    final Wrapper <Integer> aCount = new Wrapper <> (Integer.valueOf (0));
    aReader.setErrorHandler (new DefaultHandler ()
    {
      @Override
      public void error (final SAXParseException ex)
      {
        aCount.set (Integer.valueOf (aCount.get ().intValue () + 1));
      }
    });
    aReader.parse (new InputSource (new NonBlockingStringReader (sXml)));
    return aCount.get ().intValue ();
  }

  @Test
  public void testValidityOfTokenizedValues () throws Exception
  {
    // U+2070 is a name character of the fifth edition only
    final String sNmtoken = "<!DOCTYPE r [<!ELEMENT r EMPTY><!ATTLIST r a NMTOKEN #IMPLIED>]><r a='x\u2070'/>";
    assertEquals (0, _countValidityErrors (EXmlNameRules.FIFTH_EDITION, sNmtoken));
    assertEquals (1, _countValidityErrors (EXmlNameRules.FOURTH_EDITION, sNmtoken));
    final String sId = "<!DOCTYPE r [<!ELEMENT r EMPTY><!ATTLIST r a ID #IMPLIED>]><r a='\u2070'/>";
    assertEquals (0, _countValidityErrors (EXmlNameRules.FIFTH_EDITION, sId));
    assertEquals (1, _countValidityErrors (EXmlNameRules.FOURTH_EDITION, sId));
  }

  @Test
  public void testProperty () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setProperty (NAME_RULES, "fourth_edition");
    assertSame (EXmlNameRules.FOURTH_EDITION, aReader.getProperty (NAME_RULES));
    assertFalse (_isAccepted (aReader, "<\u2070/>"));
    aReader.setProperty (NAME_RULES, EXmlNameRules.FIFTH_EDITION);
    assertTrue (_isAccepted (aReader, "<\u2070/>"));
    try
    {
      aReader.setProperty (NAME_RULES, "sixth");
      fail ();
    }
    catch (final SAXNotSupportedException ex)
    {
      // expected
    }
  }

  @Test
  public void testSaxParserFactory () throws Exception
  {
    final SAXParserFactory aFactory = new PhXmlSAXParserFactory ();
    aFactory.setNamespaceAware (true);
    final SAXParser aParser = aFactory.newSAXParser ();
    aParser.setProperty (NAME_RULES, EXmlNameRules.FOURTH_EDITION);
    try
    {
      aParser.parse (new InputSource (new NonBlockingStringReader ("<\u2070/>")), new DefaultHandler ());
      fail ();
    }
    catch (final SAXParseException ex)
    {
      // expected
    }
  }
}
