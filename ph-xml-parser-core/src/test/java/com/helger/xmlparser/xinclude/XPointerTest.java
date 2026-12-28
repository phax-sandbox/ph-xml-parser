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
package com.helger.xmlparser.xinclude;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.util.Arrays;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

/**
 * Test class for class {@link XPointer}.
 *
 * @author Philip Helger
 */
public final class XPointerTest
{
  /**
   * @return The parts as "id/1/2" (or "/1/2" without ID), separated by blanks, then "|" and the
   *         unsupported schemes
   */
  @NonNull
  private static String _parts (@NonNull final String sPointer)
  {
    final XPointer aPointer = XPointer.parse (sPointer);
    assertNotNull (sPointer, aPointer);
    final StringBuilder aSB = new StringBuilder ();
    for (final XPointer.Part aPart : aPointer.getParts ())
    {
      if (!aSB.isEmpty ())
        aSB.append (' ');
      if (aPart.getID () != null)
        aSB.append (aPart.getID ());
      for (int i = 0; i < aPart.getChildSequenceLength (); i++)
        aSB.append ('/').append (aPart.getChildSequenceAt (i));
    }
    aSB.append ('|');
    aSB.append (String.join (",", aPointer.getUnsupportedSchemes ()));
    return aSB.toString ();
  }

  @Test
  public void testShorthand ()
  {
    assertEquals ("a1|", _parts ("a1"));
    assertEquals ("_x.y-z|", _parts ("_x.y-z"));
  }

  @Test
  public void testElementScheme ()
  {
    assertEquals ("/1|", _parts ("element(/1)"));
    assertEquals ("/1/22/3|", _parts ("element(/1/22/3)"));
    assertEquals ("id|", _parts ("element(id)"));
    assertEquals ("id/2/1|", _parts ("element(id/2/1)"));
    assertEquals ("a /1|", _parts ("element(a)element(/1)"));
    assertEquals ("a /1|", _parts ("element(a) \t\n element(/1)"));
  }

  @Test
  public void testElementSchemeDataThatIdentifiesNothing ()
  {
    // the part fails, the pointer is still valid
    for (final String s : new String [] { "element()", "element(/)", "element(/0)", "element(/01)", "element(a//1)", "element(1a)", "element(/1x)", "element(/1234567890)", "element(a:b)" })
      assertEquals (s, "|", _parts (s));
  }

  @Test
  public void testOtherSchemes ()
  {
    assertEquals ("|xpointer", _parts ("xpointer(/a/b[1])"));
    // xmlns() is silently skipped
    assertEquals ("/1|", _parts ("xmlns(x=urn:x) element(/1)"));
    assertEquals ("/1|p:foo", _parts ("p:foo(bar) element(/1)"));
    // escaped and nested parentheses
    assertEquals ("/1|foo", _parts ("foo(a^(^)^^(nested(x))) element(/1)"));
  }

  @Test
  public void testSyntaxErrors ()
  {
    for (final String s : Arrays.asList ("", " a", "a b", "1a", "element(/1", "element(/1))", "element(/1)x", "element(/1) ", " element(/1)", "foo(^x)", "foo(^", "(x)", "a:(x)", "foo(a(b)"))
      assertNull (s, XPointer.parse (s));
  }
}
