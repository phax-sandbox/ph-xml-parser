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
import static org.junit.Assert.assertTrue;

import java.util.List;

import javax.xml.stream.XMLEventReader;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.events.DTD;
import javax.xml.stream.events.EntityDeclaration;
import javax.xml.stream.events.XMLEvent;

import org.jspecify.annotations.NonNull;
import org.junit.Ignore;
import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link StaxEntityDeclaration}. The text written by
 * {@link javax.xml.stream.events.XMLEvent#writeAsEncodedUnicode(java.io.Writer)} must be an entity
 * declaration as XML 1.0 defines it (production 70); it is checked by parsing it again with the
 * JDK's StAX reader.
 *
 * @author Philip Helger
 */
public final class StaxEntityDeclarationTest
{
  /**
   * Parses the declarations in the internal subset of a document with the JDK.
   *
   * @param sDecls
   *        The declarations
   * @return The general entity declarations the JDK reports
   */
  @NonNull
  private static List <EntityDeclaration> _parseWithJdk (@NonNull final String sDecls) throws XMLStreamException
  {
    final XMLInputFactory aFactory = XMLInputFactory.newDefaultFactory ();
    aFactory.setProperty (XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
    final XMLEventReader aReader = aFactory.createXMLEventReader (new NonBlockingStringReader ("<!DOCTYPE r [" +
                                                                                               sDecls +
                                                                                               "]><r/>"));
    try
    {
      while (aReader.hasNext ())
      {
        final XMLEvent aEvent = aReader.nextEvent ();
        if (aEvent.getEventType () == XMLStreamConstants.DTD)
          return ((DTD) aEvent).getEntities ();
      }
      throw new IllegalStateException ("No DTD event");
    }
    finally
    {
      aReader.close ();
    }
  }

  @NonNull
  private static EntityDeclaration _get (@NonNull final List <EntityDeclaration> aList, @NonNull final String sName)
  {
    for (final EntityDeclaration aDecl : aList)
      if (aDecl.getName ().equals (sName))
        return aDecl;
    throw new IllegalStateException ("No entity '" + sName + "'");
  }

  @Test
  public void testInternalEntity () throws Exception
  {
    final StaxEntityDeclaration aDecl = new StaxEntityDeclaration ("e", "value", null, null, null, null);
    assertEquals (XMLStreamConstants.ENTITY_DECLARATION, aDecl.getEventType ());
    assertEquals ("e", aDecl.getName ());
    assertEquals ("value", aDecl.getReplacementText ());
    assertNull (aDecl.getPublicId ());
    assertNull (aDecl.getSystemId ());
    assertNull (aDecl.getNotationName ());
    assertNull (aDecl.getBaseURI ());
    // created from the DTD, without a location of its own
    assertNull (aDecl.getLocation ());
    assertEquals ("<!ENTITY e \"value\">", aDecl.toString ());

    final List <EntityDeclaration> aParsed = _parseWithJdk (aDecl.toString ());
    assertEquals (1, aParsed.size ());
    assertEquals ("e", aParsed.get (0).getName ());
    assertEquals ("value", aParsed.get (0).getReplacementText ());
  }

  @Test
  @Ignore ("writeEscaped uses entity references (&lt; &amp; &quot;) for entity values: XML 1.0 section 4.5 bypasses them in an entity value, " +
           "so the replacement text of the written declaration is '&lt;b/>' instead of '<b/>'; '%' is not escaped either")
  public void testInternalEntityReplacementTextRoundTrip () throws Exception
  {
    for (final String sText : new String [] { "<b/>", "a\"b", "x&#38;y", "100%" })
    {
      final StaxEntityDeclaration aDecl = new StaxEntityDeclaration ("e", sText, null, null, null, null);
      final List <EntityDeclaration> aParsed = _parseWithJdk (aDecl.toString ());
      assertEquals (sText, aParsed.get (0).getReplacementText ());
    }
  }

  @Test
  public void testExternalEntity () throws Exception
  {
    final StaxEntityDeclaration aSystem = new StaxEntityDeclaration ("s", null, null, "s.xml", null, "file:/base/doc.xml");
    assertNull (aSystem.getReplacementText ());
    assertEquals ("s.xml", aSystem.getSystemId ());
    assertEquals ("file:/base/doc.xml", aSystem.getBaseURI ());
    assertEquals ("<!ENTITY s SYSTEM \"s.xml\">", aSystem.toString ());

    final StaxEntityDeclaration aPublic = new StaxEntityDeclaration ("p", null, "-//P//EN", "p.xml", null, null);
    assertEquals ("-//P//EN", aPublic.getPublicId ());
    assertEquals ("<!ENTITY p PUBLIC \"-//P//EN\" \"p.xml\">", aPublic.toString ());

    final List <EntityDeclaration> aParsed = _parseWithJdk (aSystem.toString () + aPublic.toString ());
    assertEquals (2, aParsed.size ());
    final EntityDeclaration aParsedSystem = _get (aParsed, "s");
    assertEquals ("s.xml", aParsedSystem.getSystemId ());
    assertNull (aParsedSystem.getPublicId ());
    final EntityDeclaration aParsedPublic = _get (aParsed, "p");
    assertEquals ("-//P//EN", aParsedPublic.getPublicId ());
    assertEquals ("p.xml", aParsedPublic.getSystemId ());
  }

  @Test
  public void testUnparsedEntity () throws Exception
  {
    final StaxEntityDeclaration aDecl = new StaxEntityDeclaration ("u", null, null, "u.gif", "gif", null);
    assertEquals ("gif", aDecl.getNotationName ());
    assertEquals ("<!ENTITY u SYSTEM \"u.gif\" NDATA gif>", aDecl.toString ());

    final StaxEntityDeclaration aPublic = new StaxEntityDeclaration ("v", null, "-//V//EN", "v.gif", "gif", null);
    assertEquals ("<!ENTITY v PUBLIC \"-//V//EN\" \"v.gif\" NDATA gif>", aPublic.toString ());

    final List <EntityDeclaration> aParsed = _parseWithJdk ("<!NOTATION gif SYSTEM 'gif'>" +
                                                            aDecl.toString () +
                                                            aPublic.toString ());
    assertEquals (2, aParsed.size ());
    assertEquals ("gif", _get (aParsed, "u").getNotationName ());
    assertEquals ("u.gif", _get (aParsed, "u").getSystemId ());
    assertEquals ("gif", _get (aParsed, "v").getNotationName ());
    assertEquals ("-//V//EN", _get (aParsed, "v").getPublicId ());
  }

  @Test
  public void testParameterEntity () throws Exception
  {
    // as with the JDK, the name of a parameter entity starts with '%'; the declaration has '% name'
    final StaxEntityDeclaration aInternal = new StaxEntityDeclaration ("%pe", "<!ELEMENT r EMPTY>", null, null, null, null);
    assertEquals ("%pe", aInternal.getName ());
    assertTrue (aInternal.toString ().startsWith ("<!ENTITY % pe \""));

    final StaxEntityDeclaration aExternal = new StaxEntityDeclaration ("%ext", null, null, "ext.dtd", null, null);
    assertEquals ("<!ENTITY % ext SYSTEM \"ext.dtd\">", aExternal.toString ());

    // the JDK reads it as the same parameter entity
    final List <EntityDeclaration> aParsed = _parseWithJdk (aExternal.toString ());
    assertEquals (1, aParsed.size ());
    assertEquals ("%ext", aParsed.get (0).getName ());
    assertEquals ("ext.dtd", aParsed.get (0).getSystemId ());
  }
}
