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
import static org.junit.Assert.fail;

import java.io.IOException;
import java.io.Writer;
import java.util.List;

import javax.xml.namespace.QName;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.events.XMLEvent;

import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.base.io.nonblocking.NonBlockingStringWriter;

/**
 * Tests of {@link AbstractStaxEvent}: the type tests, the casts and the writing shared by the own
 * event classes ({@link StaxAttribute}, {@link StaxDtd}, {@link StaxStartDocument},
 * {@link StaxEntityDeclaration}, {@link StaxNotationDeclaration}).
 *
 * @author Philip Helger
 */
public final class AbstractStaxEventTest
{
  /**
   * A writer that fails on every write.
   */
  private static final class FailingWriter extends Writer
  {
    @Override
    public void write (final char [] aBuf, final int nOfs, final int nLen) throws IOException
    {
      throw new IOException ("write failed");
    }

    @Override
    public void flush ()
    {}

    @Override
    public void close ()
    {}
  }

  private static void _assertOnlyType (final XMLEvent aEvent, final int nType)
  {
    assertEquals (nType, aEvent.getEventType ());
    assertTrue ((nType == XMLStreamConstants.START_ELEMENT) == aEvent.isStartElement ());
    assertTrue ((nType == XMLStreamConstants.END_ELEMENT) == aEvent.isEndElement ());
    assertTrue ((nType == XMLStreamConstants.ATTRIBUTE) == aEvent.isAttribute ());
    assertTrue ((nType == XMLStreamConstants.NAMESPACE) == aEvent.isNamespace ());
    assertTrue ((nType == XMLStreamConstants.ENTITY_REFERENCE) == aEvent.isEntityReference ());
    assertTrue ((nType == XMLStreamConstants.PROCESSING_INSTRUCTION) == aEvent.isProcessingInstruction ());
    assertTrue ((nType == XMLStreamConstants.CHARACTERS) == aEvent.isCharacters ());
    assertTrue ((nType == XMLStreamConstants.START_DOCUMENT) == aEvent.isStartDocument ());
    assertTrue ((nType == XMLStreamConstants.END_DOCUMENT) == aEvent.isEndDocument ());
    // the events of this module are not schema typed
    assertNull (aEvent.getSchemaType ());
    // the casts are only valid for their own event type (a ClassCastException, as with the JDK)
    try
    {
      aEvent.asStartElement ();
      fail ();
    }
    catch (final ClassCastException ex)
    {
      // expected
    }
    try
    {
      aEvent.asEndElement ();
      fail ();
    }
    catch (final ClassCastException ex)
    {
      // expected
    }
    try
    {
      aEvent.asCharacters ();
      fail ();
    }
    catch (final ClassCastException ex)
    {
      // expected
    }
  }

  @Test
  public void testTypeTests ()
  {
    final StaxLocation aLoc = new StaxLocation (2, 3, "pub", "sys");
    final StaxAttribute aAttr = new StaxAttribute (new QName ("a"), "v", "CDATA", true, aLoc);
    _assertOnlyType (aAttr, XMLStreamConstants.ATTRIBUTE);
    assertSame (aLoc, aAttr.getLocation ());
    _assertOnlyType (new StaxStartDocument (null, null, null, false, false, null), XMLStreamConstants.START_DOCUMENT);
    _assertOnlyType (new StaxDtd ("<!DOCTYPE a>", null, null, null), XMLStreamConstants.DTD);
    _assertOnlyType (new StaxEntityDeclaration ("e", "v", null, null, null, null),
                     XMLStreamConstants.ENTITY_DECLARATION);
    _assertOnlyType (new StaxNotationDeclaration ("n", null, "n"), XMLStreamConstants.NOTATION_DECLARATION);
  }

  @Test
  public void testAttributeWriting () throws Exception
  {
    final StaxAttribute aAttr = new StaxAttribute (new QName ("urn:x", "a", "p"), "1<2&\"3\"", "CDATA", false, null);
    assertEquals (new QName ("urn:x", "a", "p"), aAttr.getName ());
    assertEquals ("1<2&\"3\"", aAttr.getValue ());
    assertEquals ("CDATA", aAttr.getDTDType ());
    assertFalse (aAttr.isSpecified ());
    final NonBlockingStringWriter aSW = new NonBlockingStringWriter ();
    aAttr.writeAsEncodedUnicode (aSW);
    assertEquals ("p:a=\"1&lt;2&amp;&quot;3&quot;\"", aSW.getAsString ());
    assertEquals (aSW.getAsString (), aAttr.toString ());

    // the written attribute gives the original value back
    final XMLEvent aSE = new PhXmlXMLInputFactory ().createXMLEventReader (new NonBlockingStringReader ("<e xmlns:p='urn:x' " +
                                                                                                        aAttr.toString () +
                                                                                                        "/>"))
                                                    .nextTag ();
    assertEquals ("1<2&\"3\"", aSE.asStartElement ().getAttributeByName (new QName ("urn:x", "a")).getValue ());

    final StaxAttribute aPlain = new StaxAttribute (new QName ("b"), "x", "ID", true, null);
    assertEquals ("b=\"x\"", aPlain.toString ());
  }

  @Test
  public void testDtdWriting ()
  {
    final StaxEntityDeclaration aEntity = new StaxEntityDeclaration ("e", "v", null, null, null, null);
    final StaxDtd aDtd = new StaxDtd ("<!DOCTYPE a [<!ENTITY e 'v'>]>", List.of (aEntity), null, null);
    assertEquals ("<!DOCTYPE a [<!ENTITY e 'v'>]>", aDtd.getDocumentTypeDeclaration ());
    assertEquals ("<!DOCTYPE a [<!ENTITY e 'v'>]>", aDtd.toString ());
    assertEquals (List.of (aEntity), aDtd.getEntities ());
  }

  @Test
  public void testWriteAsEncodedUnicodeWriterError ()
  {
    // XMLEvent.writeAsEncodedUnicode: an error of the writer is an XMLStreamException
    final XMLEvent aEvent = new StaxNotationDeclaration ("n", null, "n");
    try
    {
      aEvent.writeAsEncodedUnicode (new FailingWriter ());
      fail ();
    }
    catch (final XMLStreamException ex)
    {
      assertTrue (ex.getCause () instanceof IOException);
    }
  }
}
