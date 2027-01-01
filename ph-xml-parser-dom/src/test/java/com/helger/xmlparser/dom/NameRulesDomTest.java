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
package com.helger.xmlparser.dom;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.Test;
import org.xml.sax.SAXParseException;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.xmlparser.parser.EXmlNameRules;
import com.helger.xmlparser.sax.PhXmlXMLReader;

/**
 * Tests of the name rules property ({@link PhXmlXMLReader#PROPERTY_NAME_RULES}) as attribute of the
 * DOM factories.
 *
 * @author Philip Helger
 */
public final class NameRulesDomTest
{
  @Test
  public void testNameRules () throws Exception
  {
    // U+2070 is a name start character of the fifth edition only
    final byte [] aXml = "<\u2070/>".getBytes (StandardCharsets.UTF_8);
    for (final DocumentBuilderFactory aFactory : new DocumentBuilderFactory [] { new PhXmlFastDocumentBuilderFactory (),
                                                                                 new PhXmlCompactDocumentBuilderFactory () })
    {
      aFactory.setNamespaceAware (true);
      assertEquals ("\u2070",
                    aFactory.newDocumentBuilder ()
                            .parse (new NonBlockingByteArrayInputStream (aXml))
                            .getDocumentElement ()
                            .getTagName ());
      aFactory.setAttribute (PhXmlXMLReader.PROPERTY_NAME_RULES, EXmlNameRules.FOURTH_EDITION);
      try
      {
        aFactory.newDocumentBuilder ().parse (new NonBlockingByteArrayInputStream (aXml));
        fail ();
      }
      catch (final SAXParseException ex)
      {
        // expected
      }
    }
  }
}
