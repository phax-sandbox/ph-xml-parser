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

import java.util.List;

import javax.xml.stream.XMLEventReader;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.events.DTD;
import javax.xml.stream.events.EntityDeclaration;
import javax.xml.stream.events.XMLEvent;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.parser.XmlChars;

/**
 * Property based tests of {@link StaxEntityDeclaration#writeAsEncodedUnicode(java.io.Writer)}: the
 * declaration written for any replacement text must give that replacement text again when the JDK's
 * StAX reader and ph-xml-parser's StAX reader (both flavours) read it (#5). The written form must
 * also keep supplementary characters readable for the JDK, which drops them when they are written
 * literally (see {@link #testLiteralSupplementaryCharacter()}).
 *
 * @author Philip Helger
 */
public final class StaxEntityDeclarationPropertyTest
{
  /**
   * Replacement texts: mostly the characters with a meaning in an entity value or in markup
   * (references, quotes, line ends, white space), also any XML character.
   */
  private static final IGenerator <String> REPLACEMENT_TEXTS = Generators.oneOf (Generators.strings ("<>&%;#\"'\r\n\t x1]",
                                                                                                     0,
                                                                                                     20),
                                                                                 Generators.unicodeStrings (0, 20)
                                                                                           .filter (StaxEntityDeclarationPropertyTest::_isXmlText));

  private static boolean _isXmlText (@NonNull final String s)
  {
    // XML 1.0 production [2] Char; unpaired surrogates are no characters
    for (int i = 0; i < s.length ();)
    {
      final int c = s.codePointAt (i);
      if (!XmlChars.isXmlChar (c))
        return false;
      i += Character.charCount (c);
    }
    return true;
  }

  @NonNull
  private static String _getReplacementText (@NonNull final XMLInputFactory aFactory, @NonNull final String sDecl) throws XMLStreamException
  {
    final XMLEventReader aReader = aFactory.createXMLEventReader (new NonBlockingStringReader ("<!DOCTYPE r [" + sDecl + "]><r/>"));
    try
    {
      while (aReader.hasNext ())
      {
        final XMLEvent aEvent = aReader.nextEvent ();
        if (aEvent.getEventType () == XMLStreamConstants.DTD)
        {
          final List <?> aEntities = ((DTD) aEvent).getEntities ();
          assertEquals (sDecl, 1, aEntities.size ());
          return ((EntityDeclaration) aEntities.get (0)).getReplacementText ();
        }
      }
      throw new IllegalStateException ("No DTD event");
    }
    finally
    {
      aReader.close ();
    }
  }

  @Test
  public void testLiteralSupplementaryCharacter () throws Exception
  {
    // ph-xml-parser reads a literal supplementary character in an entity value, the JDK does not
    final String sDecl = "<!ENTITY e \"a\uD800\uDC00b\">";
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
      assertEquals ("a\uD800\uDC00b", _getReplacementText (new PhXmlXMLInputFactory (eFlavour), sDecl));
    assertEquals ("<!ENTITY e \"a&#65536;b\">",
                  new StaxEntityDeclaration ("e", "a\uD800\uDC00b", null, null, null, null).toString ());
  }

  @Test
  public void testWrittenDeclarationKeepsTheReplacementText ()
  {
    new PropertyChecker ().forAll (REPLACEMENT_TEXTS, Generators.of (EParserFlavour.values ()), (sText, eFlavour) -> {
      final String sDecl = new StaxEntityDeclaration ("e", sText, null, null, null, null).toString ();

      final XMLInputFactory aJdk = XMLInputFactory.newDefaultFactory ();
      aJdk.setProperty (XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
      assertEquals (sDecl, sText, _getReplacementText (aJdk, sDecl));

      assertEquals (sDecl, sText, _getReplacementText (new PhXmlXMLInputFactory (eFlavour), sDecl));
    });
  }
}
