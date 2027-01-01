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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import javax.xml.stream.XMLStreamConstants;

import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link StaxStartDocument}: the values of the XML declaration and the written
 * declaration, which must be read back to the same values.
 *
 * @author Philip Helger
 */
public final class StaxStartDocumentTest
{
  @Test
  public void testWithoutDeclaration ()
  {
    final StaxLocation aLoc = new StaxLocation (1, 1, null, "urn:doc");
    final StaxStartDocument aSD = new StaxStartDocument ("urn:doc", null, null, false, false, aLoc);
    assertEquals (XMLStreamConstants.START_DOCUMENT, aSD.getEventType ());
    assertTrue (aSD.isStartDocument ());
    assertSame (aLoc, aSD.getLocation ());
    assertEquals ("urn:doc", aSD.getSystemId ());
    // StartDocument: UTF-8 if no encoding was set
    assertFalse (aSD.encodingSet ());
    assertEquals ("UTF-8", aSD.getCharacterEncodingScheme ());
    // as XMLStreamReader.getVersion: null without a declaration
    assertNull (aSD.getVersion ());
    assertFalse (aSD.standaloneSet ());
    assertFalse (aSD.isStandalone ());
    // written with the default version
    assertEquals ("<?xml version=\"1.0\"?>", aSD.toString ());
  }

  @Test
  public void testFullDeclaration () throws Exception
  {
    final StaxStartDocument aSD = new StaxStartDocument (null, "ISO-8859-1", "1.0", true, true, null);
    assertTrue (aSD.encodingSet ());
    assertEquals ("ISO-8859-1", aSD.getCharacterEncodingScheme ());
    assertEquals ("1.0", aSD.getVersion ());
    assertTrue (aSD.standaloneSet ());
    assertTrue (aSD.isStandalone ());
    final String sDecl = aSD.toString ();
    assertEquals ("<?xml version=\"1.0\" encoding=\"ISO-8859-1\" standalone=\"yes\"?>", sDecl);

    // the written declaration gives the same values when read again
    final StaxStartDocument aRead = (StaxStartDocument) new PhXmlXMLInputFactory ().createXMLEventReader (new NonBlockingStringReader (sDecl +
                                                                                                                                      "<a/>"))
                                                                                   .nextEvent ();
    assertEquals ("ISO-8859-1", aRead.getCharacterEncodingScheme ());
    assertTrue (aRead.encodingSet ());
    assertEquals ("1.0", aRead.getVersion ());
    assertTrue (aRead.standaloneSet ());
    assertTrue (aRead.isStandalone ());
  }

  @Test
  public void testStandaloneNo ()
  {
    final StaxStartDocument aSD = new StaxStartDocument (null, null, "1.0", false, true, null);
    assertTrue (aSD.standaloneSet ());
    assertFalse (aSD.isStandalone ());
    assertEquals ("<?xml version=\"1.0\" standalone=\"no\"?>", aSD.toString ());
  }
}
