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
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.xmlparser.parser.SymbolTable;
import com.helger.xmlparser.parser.XmlName;

/**
 * Tests of {@link Dtd}.
 *
 * @author Philip Helger
 */
public final class DtdTest
{
  @NonNull
  private static DtdEntityDecl _internal (@NonNull final String sName, final boolean bParameter, @NonNull final String sValue)
  {
    return new DtdEntityDecl (sName, bParameter, sValue.toCharArray (), null, null, null, null, false);
  }

  @NonNull
  private static List <String> _entityNames (@NonNull final List <DtdEntityDecl> aList)
  {
    final List <String> ret = new ArrayList <> ();
    for (final DtdEntityDecl a : aList)
      ret.add (a.getName () + "=" + a.getValueAsString ());
    return ret;
  }

  @Test
  public void testBasics ()
  {
    final SymbolTable aSymbols = new SymbolTable (16, 1024);
    final XmlName aRoot = aSymbols.lookup ("root");
    final Dtd aDtd = new Dtd (aRoot);
    assertSame (aRoot, aDtd.getName ());
    assertNull (aDtd.getPublicID ());
    assertNull (aDtd.getSystemID ());
    assertNull (aDtd.getInternalSubset ());
    assertFalse (aDtd.hasExternalParts ());
    assertTrue (aDtd.getElements ().isEmpty ());
    assertTrue (aDtd.getGeneralEntities ().isEmpty ());
    assertTrue (aDtd.getNotations ().isEmpty ());

    aDtd.setPublicID ("-//P//EN");
    aDtd.setSystemID ("x.dtd");
    aDtd.setInternalSubset ("<!ELEMENT root ANY>");
    aDtd.setHasExternalParts (true);
    assertEquals ("-//P//EN", aDtd.getPublicID ());
    assertEquals ("x.dtd", aDtd.getSystemID ());
    assertEquals ("<!ELEMENT root ANY>", aDtd.getInternalSubset ());
    assertTrue (aDtd.hasExternalParts ());
    aDtd.setPublicID (null);
    aDtd.setSystemID (null);
    aDtd.setInternalSubset (null);
    aDtd.setHasExternalParts (false);
    assertNull (aDtd.getPublicID ());
    assertNull (aDtd.getSystemID ());
    assertNull (aDtd.getInternalSubset ());
    assertFalse (aDtd.hasExternalParts ());
  }

  @Test
  public void testElements ()
  {
    final SymbolTable aSymbols = new SymbolTable (16, 1024);
    final Dtd aDtd = new Dtd (aSymbols.lookup ("r"));
    final XmlName aB = aSymbols.lookup ("b");
    final XmlName aA = aSymbols.lookup ("a");
    assertNull (aDtd.getElement (aB));
    final DtdElementDecl aDeclB = aDtd.getOrCreateElement (aB);
    assertSame (aB, aDeclB.getName ());
    assertFalse (aDeclB.isDeclared ());
    // the same object on the next call
    assertSame (aDeclB, aDtd.getOrCreateElement (aB));
    assertSame (aDeclB, aDtd.getElement (aB));
    final DtdElementDecl aDeclA = aDtd.getOrCreateElement (aA);
    assertNotSame (aDeclA, aDeclB);
    // creation order
    assertEquals ("[b, a]", aDtd.getElements ().keySet ().toString ());
    // the internal map
    assertSame (aDtd.getElements (), aDtd.getElements ());
  }

  @Test
  public void testEntitiesFirstDeclarationWins ()
  {
    final Dtd aDtd = new Dtd (new SymbolTable (16, 1024).lookup ("r"));
    assertTrue (aDtd.addEntity (_internal ("e", false, "first")));
    assertFalse (aDtd.addEntity (_internal ("e", false, "second")));
    assertEquals ("first", aDtd.getGeneralEntity ("e").getValueAsString ());

    // parameter entities are a separate name space
    assertNull (aDtd.getParameterEntity ("e"));
    assertTrue (aDtd.addEntity (_internal ("e", true, "pe-first")));
    assertFalse (aDtd.addEntity (_internal ("e", true, "pe-second")));
    assertEquals ("pe-first", aDtd.getParameterEntity ("e").getValueAsString ());
    assertEquals ("first", aDtd.getGeneralEntity ("e").getValueAsString ());

    // declaration order, parameter entities are not listed
    assertTrue (aDtd.addEntity (_internal ("z", false, "1")));
    assertTrue (aDtd.addEntity (_internal ("a", false, "2")));
    assertEquals ("[e=first, z=1, a=2]", _entityNames (aDtd.getGeneralEntities ()).toString ());
    assertNull (aDtd.getGeneralEntity ("unknown"));
    assertNull (aDtd.getParameterEntity ("unknown"));

    // the list is a copy
    aDtd.getGeneralEntities ().clear ();
    assertEquals (3, aDtd.getGeneralEntities ().size ());
  }

  @Test
  public void testNotations ()
  {
    final Dtd aDtd = new Dtd (new SymbolTable (16, 1024).lookup ("r"));
    final DtdNotationDecl aN1 = new DtdNotationDecl ("n", null, "first", null);
    assertTrue (aDtd.addNotation (aN1));
    assertFalse (aDtd.addNotation (new DtdNotationDecl ("n", null, "second", null)));
    assertSame (aN1, aDtd.getNotation ("n"));
    assertTrue (aDtd.addNotation (new DtdNotationDecl ("m", "-//M//EN", null, null)));
    assertNull (aDtd.getNotation ("x"));
    final List <String> aNames = new ArrayList <> ();
    for (final DtdNotationDecl a : aDtd.getNotations ())
      aNames.add (a.getName ());
    assertEquals ("[n, m]", aNames.toString ());
    aDtd.getNotations ().clear ();
    assertEquals (2, aDtd.getNotations ().size ());
  }
}
