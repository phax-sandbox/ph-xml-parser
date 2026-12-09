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

import org.junit.Test;

/**
 * Tests of {@link DtdEntityDecl} and {@link DtdNotationDecl}.
 *
 * @author Philip Helger
 */
public final class DtdEntityDeclTest
{
  @Test
  public void testInternal ()
  {
    final char [] aValue = "repl".toCharArray ();
    final DtdEntityDecl aDecl = new DtdEntityDecl ("e", false, aValue, null, null, "file:/base.dtd", null, true);
    assertEquals ("e", aDecl.getName ());
    assertFalse (aDecl.isParameter ());
    assertTrue (aDecl.isInternal ());
    assertFalse (aDecl.isExternal ());
    assertFalse (aDecl.isUnparsed ());
    // the internal array
    assertSame (aValue, aDecl.getValue ());
    assertEquals ("repl", aDecl.getValueAsString ());
    // a new string each time
    assertNotSame (aDecl.getValueAsString (), aDecl.getValueAsString ());
    assertNull (aDecl.getPublicID ());
    assertNull (aDecl.getSystemID ());
    assertEquals ("file:/base.dtd", aDecl.getBaseURI ());
    assertNull (aDecl.getNotation ());
    assertTrue (aDecl.isExternalDecl ());

    // an empty replacement text is still internal
    final DtdEntityDecl aEmpty = new DtdEntityDecl ("x", true, new char [0], null, null, null, null, false);
    assertTrue (aEmpty.isInternal ());
    assertTrue (aEmpty.isParameter ());
    assertEquals ("", aEmpty.getValueAsString ());
    assertFalse (aEmpty.isExternalDecl ());
  }

  @Test
  public void testExternalParsed ()
  {
    final DtdEntityDecl aDecl = new DtdEntityDecl ("ext", false, null, "-//P//EN", "ext.xml", "http://x.org/doc.xml", null, false);
    assertFalse (aDecl.isInternal ());
    assertTrue (aDecl.isExternal ());
    assertFalse (aDecl.isUnparsed ());
    assertNull (aDecl.getValue ());
    assertNull (aDecl.getValueAsString ());
    assertEquals ("-//P//EN", aDecl.getPublicID ());
    // as written, not resolved
    assertEquals ("ext.xml", aDecl.getSystemID ());
    assertEquals ("http://x.org/doc.xml", aDecl.getBaseURI ());
  }

  @Test
  public void testUnparsed ()
  {
    final DtdEntityDecl aDecl = new DtdEntityDecl ("pic", false, null, null, "pic.png", null, "png", false);
    assertTrue (aDecl.isExternal ());
    assertTrue (aDecl.isUnparsed ());
    assertEquals ("png", aDecl.getNotation ());
  }

  @Test
  public void testInUse ()
  {
    final DtdEntityDecl aDecl = new DtdEntityDecl ("e", false, "x".toCharArray (), null, null, null, null, false);
    assertFalse (aDecl.isInUse ());
    aDecl.setInUse (true);
    assertTrue (aDecl.isInUse ());
    aDecl.setInUse (false);
    assertFalse (aDecl.isInUse ());
  }

  @Test
  public void testNotation ()
  {
    final DtdNotationDecl aDecl = new DtdNotationDecl ("png", "-//PNG//EN", "png.exe", "file:/dtd/x.dtd");
    assertEquals ("png", aDecl.getName ());
    assertEquals ("-//PNG//EN", aDecl.getPublicID ());
    assertEquals ("png.exe", aDecl.getSystemID ());
    assertEquals ("file:/dtd/x.dtd", aDecl.getBaseURI ());
    final DtdNotationDecl aPublicOnly = new DtdNotationDecl ("gif", "-//GIF//EN", null, null);
    assertNull (aPublicOnly.getSystemID ());
    assertNull (aPublicOnly.getBaseURI ());
  }
}
