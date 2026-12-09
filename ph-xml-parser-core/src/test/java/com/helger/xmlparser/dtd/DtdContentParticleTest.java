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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.Test;

import com.helger.xmlparser.parser.SymbolTable;
import com.helger.xmlparser.parser.XmlName;

/**
 * Tests of {@link DtdContentParticle} and the enums of the DTD model.
 *
 * @author Philip Helger
 */
public final class DtdContentParticleTest
{
  @Test
  public void testName ()
  {
    final XmlName aName = new SymbolTable (16, 1024).lookup ("p:a");
    final DtdContentParticle aCP = new DtdContentParticle (DtdContentParticle.KIND_NAME, aName);
    assertEquals (DtdContentParticle.KIND_NAME, aCP.getKind ());
    assertSame (aName, aCP.getName ());
    assertNull (aCP.getChildren ());
    assertEquals (0, aCP.getOccurrence ());
    assertEquals ("p:a", aCP.toString ());
    aCP.setOccurrence ('+');
    assertEquals ('+', aCP.getOccurrence ());
    assertEquals ("p:a+", aCP.toString ());
  }

  @Test
  public void testGroups ()
  {
    final SymbolTable aSymbols = new SymbolTable (16, 1024);
    final DtdContentParticle aSeq = new DtdContentParticle (DtdContentParticle.KIND_SEQ, null);
    assertNull (aSeq.getName ());
    assertTrue (aSeq.getChildren ().isEmpty ());
    aSeq.addChild (new DtdContentParticle (DtdContentParticle.KIND_NAME, aSymbols.lookup ("a")));
    final DtdContentParticle aChoice = new DtdContentParticle (DtdContentParticle.KIND_CHOICE, null);
    final DtdContentParticle aB = new DtdContentParticle (DtdContentParticle.KIND_NAME, aSymbols.lookup ("b"));
    aB.setOccurrence ('?');
    aChoice.addChild (aB);
    aChoice.addChild (new DtdContentParticle (DtdContentParticle.KIND_NAME, aSymbols.lookup ("c")));
    aChoice.setOccurrence ('*');
    aSeq.addChild (aChoice);
    assertEquals (2, aSeq.getChildren ().size ());
    assertSame (aChoice, aSeq.getChildren ().get (1));
    assertEquals ("(a,(b?|c)*)", aSeq.toString ());
    final StringBuilder aSB = new StringBuilder ("x");
    aSeq.appendTo (aSB);
    assertEquals ("x(a,(b?|c)*)", aSB.toString ());
    aSeq.setOccurrence ((char) 0);
    assertEquals ("(a,(b?|c)*)", aSeq.toString ());
  }

  @Test
  public void testEnums ()
  {
    assertEquals ("NMTOKEN", EDtdAttributeType.ENUMERATION.getSaxName ());
    assertEquals ("NOTATION", EDtdAttributeType.NOTATION.getSaxName ());
    for (final EDtdAttributeType e : EDtdAttributeType.values ())
    {
      if (e != EDtdAttributeType.ENUMERATION)
        assertEquals (e.name (), e.getSaxName ());
      assertEquals (e.name (), Boolean.valueOf (e != EDtdAttributeType.CDATA), Boolean.valueOf (e.isTokenized ()));
      assertSame (e, EDtdAttributeType.valueOf (e.name ()));
    }
    assertEquals (10, EDtdAttributeType.values ().length);
    assertEquals ("[UNDECLARED, EMPTY, ANY, MIXED, CHILDREN]", Arrays.toString (EDtdContentType.values ()));
    assertEquals ("[REQUIRED, IMPLIED, FIXED, DEFAULT]", Arrays.toString (EDtdDefaultType.values ()));
  }
}
