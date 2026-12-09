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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.xmlparser.parser.SymbolTable;
import com.helger.xmlparser.parser.XmlName;

/**
 * Tests of {@link DtdAttributeDecl}.
 *
 * @author Philip Helger
 */
public final class DtdAttributeDeclTest
{
  private final SymbolTable m_aSymbols = new SymbolTable (16, 1024);

  @NonNull
  private DtdAttributeDecl _decl (@NonNull final EDtdAttributeType eType,
                                  final String @Nullable [] aEnum,
                                  @NonNull final EDtdDefaultType eDefault,
                                  @Nullable final String sDefault)
  {
    return new DtdAttributeDecl (m_aSymbols.lookup ("e"), m_aSymbols.lookup ("a"), eType, aEnum, eDefault, sDefault, true);
  }

  @Test
  public void testGetters ()
  {
    final XmlName aElem = m_aSymbols.lookup ("e");
    final XmlName aAttr = m_aSymbols.lookup ("a");
    final String [] aEnum = { "x", "y" };
    final DtdAttributeDecl aDecl = new DtdAttributeDecl (aElem, aAttr, EDtdAttributeType.ENUMERATION, aEnum, EDtdDefaultType.FIXED, "x", true);
    assertSame (aElem, aDecl.getElementName ());
    assertSame (aAttr, aDecl.getName ());
    assertEquals (EDtdAttributeType.ENUMERATION, aDecl.getType ());
    assertArrayEquals (aEnum, aDecl.getEnumeration ());
    assertEquals (EDtdDefaultType.FIXED, aDecl.getDefaultType ());
    assertEquals ("x", aDecl.getDefaultValue ());
    assertTrue (aDecl.hasDefaultValue ());
    assertTrue (aDecl.isExternal ());

    final DtdAttributeDecl aDecl2 = new DtdAttributeDecl (aElem, aAttr, EDtdAttributeType.CDATA, null, EDtdDefaultType.IMPLIED, null, false);
    assertNull (aDecl2.getEnumeration ());
    assertNull (aDecl2.getDefaultValue ());
    assertFalse (aDecl2.hasDefaultValue ());
    assertFalse (aDecl2.isExternal ());
  }

  @Test
  public void testTypeString ()
  {
    // the form of DeclHandler.attributeDecl
    for (final EDtdAttributeType eType : new EDtdAttributeType [] { EDtdAttributeType.CDATA,
                                                                    EDtdAttributeType.ID,
                                                                    EDtdAttributeType.IDREF,
                                                                    EDtdAttributeType.IDREFS,
                                                                    EDtdAttributeType.ENTITY,
                                                                    EDtdAttributeType.ENTITIES,
                                                                    EDtdAttributeType.NMTOKEN,
                                                                    EDtdAttributeType.NMTOKENS })
      assertEquals (eType.name (), _decl (eType, null, EDtdDefaultType.IMPLIED, null).getTypeString ());
    assertEquals ("NOTATION (gif|png)",
                  _decl (EDtdAttributeType.NOTATION, new String [] { "gif", "png" }, EDtdDefaultType.IMPLIED, null).getTypeString ());
    assertEquals ("NOTATION (gif)", _decl (EDtdAttributeType.NOTATION, new String [] { "gif" }, EDtdDefaultType.IMPLIED, null).getTypeString ());
    assertEquals ("(x|y|z)", _decl (EDtdAttributeType.ENUMERATION, new String [] { "x", "y", "z" }, EDtdDefaultType.IMPLIED, null).getTypeString ());
    assertEquals ("(x)", _decl (EDtdAttributeType.ENUMERATION, new String [] { "x" }, EDtdDefaultType.IMPLIED, null).getTypeString ());
  }

  @Test
  public void testModeString ()
  {
    assertEquals ("#REQUIRED", _decl (EDtdAttributeType.CDATA, null, EDtdDefaultType.REQUIRED, null).getModeString ());
    assertEquals ("#IMPLIED", _decl (EDtdAttributeType.CDATA, null, EDtdDefaultType.IMPLIED, null).getModeString ());
    assertEquals ("#FIXED", _decl (EDtdAttributeType.CDATA, null, EDtdDefaultType.FIXED, "v").getModeString ());
    assertNull (_decl (EDtdAttributeType.CDATA, null, EDtdDefaultType.DEFAULT, "v").getModeString ());
  }
}
