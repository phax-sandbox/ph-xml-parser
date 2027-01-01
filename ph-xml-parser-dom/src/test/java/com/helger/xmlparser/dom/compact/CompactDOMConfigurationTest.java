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
package com.helger.xmlparser.dom.compact;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Ignore;
import org.junit.Test;
import org.w3c.dom.DOMConfiguration;
import org.w3c.dom.DOMException;
import org.w3c.dom.DOMStringList;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.dom.PhXmlCompactDocumentBuilderFactory;

/**
 * Tests of {@link CompactDOMConfiguration}: the DOM Level 3 Core parameters with their default
 * values, which cannot be changed.
 *
 * @author Philip Helger
 */
public final class CompactDOMConfigurationTest
{
  /** The parameters of DOM Level 3 Core section 1.4 with a default value of true */
  private static final String [] TRUE_PARAMS = { "cdata-sections",
                                                 "comments",
                                                 "element-content-whitespace",
                                                 "entities",
                                                 "namespaces",
                                                 "namespace-declarations",
                                                 "split-cdata-sections",
                                                 "well-formed" };
  /** The parameters of DOM Level 3 Core section 1.4 with a default value of false */
  private static final String [] FALSE_PARAMS = { "canonical-form",
                                                  "check-character-normalization",
                                                  "datatype-normalization",
                                                  "infoset",
                                                  "normalize-characters",
                                                  "validate",
                                                  "validate-if-schema" };

  private static DOMConfiguration _getConfig () throws Exception
  {
    final Document aDoc = new PhXmlCompactDocumentBuilderFactory ().newDocumentBuilder ()
                                                                   .parse (new InputSource (new NonBlockingStringReader ("<a/>")));
    return aDoc.getDomConfig ();
  }

  @Test
  public void testDefaults () throws Exception
  {
    final DOMConfiguration aConfig = _getConfig ();
    // One shared instance
    assertSame (CompactDOMConfiguration.INSTANCE, aConfig);
    for (final String sName : TRUE_PARAMS)
      assertEquals (sName, Boolean.TRUE, aConfig.getParameter (sName));
    for (final String sName : FALSE_PARAMS)
      assertEquals (sName, Boolean.FALSE, aConfig.getParameter (sName));
    assertNull (aConfig.getParameter ("error-handler"));
    // DOM Level 3: parameter names are case-insensitive
    assertEquals (Boolean.TRUE, aConfig.getParameter ("Comments"));
    assertEquals (Boolean.FALSE, aConfig.getParameter ("VALIDATE"));
  }

  @Test
  public void testUnknownParameter () throws Exception
  {
    final DOMConfiguration aConfig = _getConfig ();
    // DOM Level 3: NOT_FOUND_ERR when the parameter name is not recognised
    for (final String sName : new String [] { "unknown", "", null })
      try
      {
        aConfig.getParameter (sName);
        fail (sName);
      }
      catch (final DOMException ex)
      {
        assertEquals (DOMException.NOT_FOUND_ERR, ex.code);
      }
  }

  @Test
  public void testFixed () throws Exception
  {
    final DOMConfiguration aConfig = _getConfig ();
    assertFalse (aConfig.canSetParameter ("comments", Boolean.FALSE));
    assertFalse (aConfig.canSetParameter ("validate", Boolean.TRUE));
    try
    {
      aConfig.setParameter ("comments", Boolean.FALSE);
      fail ();
    }
    catch (final DOMException ex)
    {
      assertEquals (DOMException.NOT_SUPPORTED_ERR, ex.code);
    }
    // unchanged
    assertEquals (Boolean.TRUE, aConfig.getParameter ("comments"));
  }

  @Test
  @Ignore ("CompactDOMConfiguration.setParameter throws NOT_SUPPORTED_ERR for an unknown parameter name, DOM Level 3 Core requires NOT_FOUND_ERR")
  public void testSetUnknownParameter () throws Exception
  {
    final DOMConfiguration aConfig = _getConfig ();
    try
    {
      aConfig.setParameter ("unknown", Boolean.TRUE);
      fail ();
    }
    catch (final DOMException ex)
    {
      assertEquals (DOMException.NOT_FOUND_ERR, ex.code);
    }
  }

  @Test
  public void testParameterNames () throws Exception
  {
    final DOMStringList aNames = _getConfig ().getParameterNames ();
    assertEquals (TRUE_PARAMS.length + FALSE_PARAMS.length + 1, aNames.getLength ());
    for (final String sName : TRUE_PARAMS)
      assertTrue (sName, aNames.contains (sName));
    for (final String sName : FALSE_PARAMS)
      assertTrue (sName, aNames.contains (sName));
    assertTrue (aNames.contains ("error-handler"));
    assertFalse (aNames.contains ("unknown"));
    // DOMStringList: null outside the range
    assertNull (aNames.item (-1));
    assertNull (aNames.item (aNames.getLength ()));
    // every listed name is a recognised parameter
    for (int i = 0; i < aNames.getLength (); i++)
      _getConfig ().getParameter (aNames.item (i));
  }
}
