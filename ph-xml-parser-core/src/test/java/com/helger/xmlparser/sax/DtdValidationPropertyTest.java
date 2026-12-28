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
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.dtd.DtdContentAutomatonPropertyTest;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Property based test of DTD validation through SAX: for random content models and random child
 * sequences, the validating parser reports exactly one error if and only if a regular expression
 * built from the same model does not match the children.
 *
 * @author Philip Helger
 */
public final class DtdValidationPropertyTest
{
  /**
   * @param sModel
   *        A content model over one letter names, e.g. <code>(a,(b|c)*)</code>
   * @return The equivalent regular expression: groups become non-capturing groups, sequences a
   *         concatenation
   */
  @NonNull
  private static String _toRegex (@NonNull final String sModel)
  {
    return sModel.replace ("(", "(?:").replace (",", "");
  }

  @NonNull
  private static List <String> _validate (@NonNull final EParserFlavour eFlavour,
                                          @NonNull final String sModel,
                                          @NonNull final List <String> aChildren) throws Exception
  {
    final StringBuilder aSB = new StringBuilder ("<!DOCTYPE r [<!ELEMENT r ").append (sModel)
                                                                             .append (">")
                                                                             .append ("<!ELEMENT a EMPTY><!ELEMENT b EMPTY><!ELEMENT c EMPTY>]>\n<r>");
    for (final String sChild : aChildren)
      aSB.append ("\n  <").append (sChild).append ("/>");
    aSB.append ("\n</r>");
    final PhXmlXMLReader aReader = new PhXmlXMLReader (eFlavour);
    aReader.setFeature ("http://xml.org/sax/features/validation", true);
    final List <String> ret = new ArrayList <> ();
    aReader.setErrorHandler (new DefaultHandler2 ()
    {
      @Override
      public void error (final SAXParseException ex)
      {
        ret.add (ex.getMessage ());
      }
    });
    aReader.parse (new InputSource (new NonBlockingStringReader (aSB.toString ())));
    return ret;
  }

  @Test
  public void testValidationVerdictEqualsRegex ()
  {
    new PropertyChecker ().forAll (DtdContentAutomatonPropertyTest.MODELS,
                                   DtdContentAutomatonPropertyTest.CHILDREN,
                                   Generators.of (EParserFlavour.values ()),
                                   (sModel, aChildren, eFlavour) -> {
                                     final boolean bMatches = DtdContentAutomatonPropertyTest.regexMatches (Pattern.compile (_toRegex (sModel)),
                                                                                                            String.join ("", aChildren));
                                     final List <String> aErrors = _validate (eFlavour, sModel, aChildren);
                                     // a mismatch is reported once: the content stays in the error
                                     // state afterwards
                                     assertEquals (sModel + " " + aChildren + " " + aErrors, bMatches ? 0 : 1, aErrors.size ());
                                   });
  }
}
