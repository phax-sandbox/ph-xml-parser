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
import static org.junit.Assert.assertNull;

import java.util.List;

import javax.xml.stream.XMLEventReader;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.events.DTD;
import javax.xml.stream.events.NotationDeclaration;
import javax.xml.stream.events.XMLEvent;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link StaxNotationDeclaration}. The written text must be a notation declaration as XML
 * 1.0 defines it (production 82); it is checked by parsing it again with the JDK's StAX reader.
 *
 * @author Philip Helger
 */
public final class StaxNotationDeclarationTest
{
  @NonNull
  private static List <NotationDeclaration> _parseWithJdk (@NonNull final String sDecls) throws XMLStreamException
  {
    final XMLEventReader aReader = XMLInputFactory.newDefaultFactory ()
                                                  .createXMLEventReader (new NonBlockingStringReader ("<!DOCTYPE r [" +
                                                                                                      sDecls +
                                                                                                      "]><r/>"));
    try
    {
      while (aReader.hasNext ())
      {
        final XMLEvent aEvent = aReader.nextEvent ();
        if (aEvent.getEventType () == XMLStreamConstants.DTD)
          return ((DTD) aEvent).getNotations ();
      }
      throw new IllegalStateException ("No DTD event");
    }
    finally
    {
      aReader.close ();
    }
  }

  @Test
  public void testSystem () throws Exception
  {
    final StaxNotationDeclaration aDecl = new StaxNotationDeclaration ("gif", null, "image/gif");
    assertEquals (XMLStreamConstants.NOTATION_DECLARATION, aDecl.getEventType ());
    assertEquals ("gif", aDecl.getName ());
    assertNull (aDecl.getPublicId ());
    assertEquals ("image/gif", aDecl.getSystemId ());
    assertNull (aDecl.getLocation ());
    assertEquals ("<!NOTATION gif SYSTEM \"image/gif\">", aDecl.toString ());

    final List <NotationDeclaration> aParsed = _parseWithJdk (aDecl.toString ());
    assertEquals (1, aParsed.size ());
    assertEquals ("gif", aParsed.get (0).getName ());
    assertEquals ("image/gif", aParsed.get (0).getSystemId ());
    assertNull (aParsed.get (0).getPublicId ());
  }

  @Test
  public void testPublic () throws Exception
  {
    // a public ID alone is allowed for notations (production 83, PublicID)
    final StaxNotationDeclaration aPublicOnly = new StaxNotationDeclaration ("p", "-//P//EN", null);
    assertEquals ("-//P//EN", aPublicOnly.getPublicId ());
    assertNull (aPublicOnly.getSystemId ());
    assertEquals ("<!NOTATION p PUBLIC \"-//P//EN\">", aPublicOnly.toString ());

    final StaxNotationDeclaration aBoth = new StaxNotationDeclaration ("q", "-//Q//EN", "q.bin");
    assertEquals ("<!NOTATION q PUBLIC \"-//Q//EN\" \"q.bin\">", aBoth.toString ());

    final List <NotationDeclaration> aParsed = _parseWithJdk (aPublicOnly.toString () + aBoth.toString ());
    assertEquals (2, aParsed.size ());
    assertEquals ("p", aParsed.get (0).getName ());
    assertEquals ("-//P//EN", aParsed.get (0).getPublicId ());
    assertNull (aParsed.get (0).getSystemId ());
    assertEquals ("q", aParsed.get (1).getName ());
    assertEquals ("-//Q//EN", aParsed.get (1).getPublicId ());
    assertEquals ("q.bin", aParsed.get (1).getSystemId ());
  }
}
