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
package com.helger.xmlparser.dtd;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

import com.helger.xmlparser.parser.SymbolTable;
import com.helger.xmlparser.parser.XmlName;

/**
 * Tests of {@link DtdElementDecl}.
 *
 * @author Philip Helger
 */
public final class DtdElementDeclTest
{
  @Test
  public void testUndeclared ()
  {
    final XmlName aName = new SymbolTable (16, 1024).lookup ("e");
    final DtdElementDecl aDecl = new DtdElementDecl (aName);
    assertSame (aName, aDecl.getName ());
    assertEquals (EDtdContentType.UNDECLARED, aDecl.getContentType ());
    assertFalse (aDecl.isDeclared ());
    assertFalse (aDecl.hasElementContent ());
    assertNull (aDecl.getModel ());
    assertNull (aDecl.getMixedNames ());
    assertNull (aDecl.getModelString ());
    assertNull (aDecl.getAutomaton ());
    assertFalse (aDecl.isExternal ());
    assertEquals (0, aDecl.getAttributeCount ());
    assertTrue (aDecl.getAttributes ().isEmpty ());
    assertFalse (aDecl.needsAttributeProcessing ());
    assertNull (aDecl.getIDAttribute ());
    assertNull (aDecl.getNotationAttribute ());
  }

  @Test
  public void testDeclarations ()
  {
    final SymbolTable aSymbols = new SymbolTable (16, 1024);
    final DtdElementDecl aDecl = new DtdElementDecl (aSymbols.lookup ("e"));

    aDecl.setDeclaration (EDtdContentType.EMPTY, null, null, "EMPTY", false);
    assertTrue (aDecl.isDeclared ());
    assertFalse (aDecl.hasElementContent ());
    assertEquals ("EMPTY", aDecl.getModelString ());
    assertNull (aDecl.getAutomaton ());

    aDecl.setDeclaration (EDtdContentType.ANY, null, null, "ANY", true);
    assertEquals (EDtdContentType.ANY, aDecl.getContentType ());
    assertFalse (aDecl.hasElementContent ());
    assertTrue (aDecl.isExternal ());
    assertNull (aDecl.getAutomaton ());

    final List <XmlName> aMixed = List.of (aSymbols.lookup ("a"), aSymbols.lookup ("b"));
    aDecl.setDeclaration (EDtdContentType.MIXED, null, aMixed, "(#PCDATA|a|b)*", false);
    assertEquals (EDtdContentType.MIXED, aDecl.getContentType ());
    assertFalse (aDecl.hasElementContent ());
    assertSame (aMixed, aDecl.getMixedNames ());
    assertNull (aDecl.getAutomaton ());

    final DtdContentParticle aModel = new ContentModelHelper (aSymbols).parse ("(a,b*)");
    aDecl.setDeclaration (EDtdContentType.CHILDREN, aModel, null, aModel.toString (), false);
    assertTrue (aDecl.hasElementContent ());
    assertSame (aModel, aDecl.getModel ());
    assertEquals ("(a,b*)", aDecl.getModelString ());
    final DtdContentAutomaton aAutomaton = aDecl.getAutomaton ();
    assertNotNull (aAutomaton);
    // created once
    assertSame (aAutomaton, aDecl.getAutomaton ());
  }

  @Test
  public void testAttributesFirstDeclarationWins ()
  {
    final SymbolTable aSymbols = new SymbolTable (16, 1024);
    final XmlName aElem = aSymbols.lookup ("e");
    final XmlName aX = aSymbols.lookup ("x");
    final XmlName aY = aSymbols.lookup ("y");
    final DtdElementDecl aDecl = new DtdElementDecl (aElem);

    // CDATA #IMPLIED needs no processing
    final DtdAttributeDecl aX1 = new DtdAttributeDecl (aElem, aX, EDtdAttributeType.CDATA, null, EDtdDefaultType.IMPLIED, null, false);
    assertTrue (aDecl.addAttribute (aX1));
    assertFalse (aDecl.needsAttributeProcessing ());
    // the second declaration of x is ignored
    final DtdAttributeDecl aX2 = new DtdAttributeDecl (aElem, aX, EDtdAttributeType.ID, null, EDtdDefaultType.REQUIRED, null, false);
    assertFalse (aDecl.addAttribute (aX2));
    assertSame (aX1, aDecl.getAttribute (aX));
    assertFalse (aDecl.needsAttributeProcessing ());
    assertEquals (1, aDecl.getAttributeCount ());

    // a default value needs processing
    assertTrue (aDecl.addAttribute (new DtdAttributeDecl (aElem, aY, EDtdAttributeType.CDATA, null, EDtdDefaultType.DEFAULT, "d", false)));
    assertTrue (aDecl.needsAttributeProcessing ());
    assertEquals (2, aDecl.getAttributeCount ());
    assertEquals (2, aDecl.getAttributes ().size ());
    assertNull (aDecl.getAttribute (aSymbols.lookup ("z")));
    // names are compared by identity
    assertNull (aDecl.getAttribute (new SymbolTable (16, 1024).lookup ("x")));
  }

  @Test
  public void testTokenizedTypeNeedsProcessing ()
  {
    final SymbolTable aSymbols = new SymbolTable (16, 1024);
    final XmlName aElem = aSymbols.lookup ("e");
    for (final EDtdAttributeType eType : EDtdAttributeType.values ())
    {
      final DtdElementDecl aDecl = new DtdElementDecl (aElem);
      aDecl.addAttribute (new DtdAttributeDecl (aElem,
                                                aSymbols.lookup ("a"),
                                                eType,
                                                new String [] { "v" },
                                                EDtdDefaultType.IMPLIED,
                                                null,
                                                false));
      assertEquals (eType.name (), Boolean.valueOf (eType != EDtdAttributeType.CDATA), Boolean.valueOf (aDecl.needsAttributeProcessing ()));
    }
  }

  @Test
  public void testIDAndNotationAttribute ()
  {
    final SymbolTable aSymbols = new SymbolTable (16, 1024);
    final XmlName aElem = aSymbols.lookup ("e");
    final DtdElementDecl aDecl = new DtdElementDecl (aElem);
    final DtdAttributeDecl aID = new DtdAttributeDecl (aElem, aSymbols.lookup ("i"), EDtdAttributeType.ID, null, EDtdDefaultType.IMPLIED, null, false);
    final DtdAttributeDecl aNotation = new DtdAttributeDecl (aElem,
                                                             aSymbols.lookup ("n"),
                                                             EDtdAttributeType.NOTATION,
                                                             new String [] { "png" },
                                                             EDtdDefaultType.IMPLIED,
                                                             null,
                                                             false);
    aDecl.setIDAttribute (aID);
    aDecl.setNotationAttribute (aNotation);
    assertSame (aID, aDecl.getIDAttribute ());
    assertSame (aNotation, aDecl.getNotationAttribute ());
    aDecl.setIDAttribute (null);
    aDecl.setNotationAttribute (null);
    assertNull (aDecl.getIDAttribute ());
    assertNull (aDecl.getNotationAttribute ());
  }
}
