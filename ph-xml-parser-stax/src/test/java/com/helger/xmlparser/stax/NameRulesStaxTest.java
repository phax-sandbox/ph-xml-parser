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
import static org.junit.Assert.assertSame;
import static org.junit.Assert.fail;

import javax.xml.stream.XMLStreamException;

import org.junit.Test;

import com.helger.xmlparser.parser.EXmlNameRules;
import com.helger.xmlparser.sax.PhXmlXMLReader;

/**
 * Tests of the name rules property ({@link PhXmlXMLReader#PROPERTY_NAME_RULES}) on the StAX
 * factory.
 *
 * @author Philip Helger
 */
public final class NameRulesStaxTest
{
  @Test
  public void testNameRules () throws Exception
  {
    // U+2070 is a name start character of the fifth edition only
    final String sXml = "<\u2070/>";
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      assertSame (EXmlNameRules.FIFTH_EDITION, aFactory.getProperty (PhXmlXMLReader.PROPERTY_NAME_RULES));
      events (aFactory, sXml);
      aFactory.setProperty (PhXmlXMLReader.PROPERTY_NAME_RULES, "FOURTH_EDITION");
      assertSame (EXmlNameRules.FOURTH_EDITION, aFactory.getProperty (PhXmlXMLReader.PROPERTY_NAME_RULES));
      try
      {
        events (aFactory, sXml);
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
      // The surrogate pair of a supplementary character
      try
      {
        events (aFactory, "<a\uD83D\uDE00/>");
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
    }
  }
}
