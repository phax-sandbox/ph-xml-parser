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
package com.helger.xmlparser.parser;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Tests of {@link TextBuffer}.
 *
 * @author Philip Helger
 */
public final class TextBufferTest
{
  @Test
  public void testInitialCapacity ()
  {
    assertEquals (16, new TextBuffer (0).getChars ().length);
    assertEquals (16, new TextBuffer (15).getChars ().length);
    assertEquals (16, new TextBuffer (16).getChars ().length);
    assertEquals (100, new TextBuffer (100).getChars ().length);
    final TextBuffer a = new TextBuffer (0);
    assertEquals (0, a.length ());
    assertEquals ("", a.toString ());
  }

  @Test
  public void testAppendAndGrow ()
  {
    final TextBuffer a = new TextBuffer (0);
    final StringBuilder aSB = new StringBuilder ();
    for (int i = 0; i < 100; i++)
    {
      final char c = (char) ('a' + i % 26);
      a.append (c);
      aSB.append (c);
      assertEquals (i + 1, a.length ());
    }
    assertEquals (aSB.toString (), a.toString ());
    assertTrue (a.getChars ().length >= 100);
    assertEquals (aSB.substring (10, 20), a.substring (10, 20));
    assertEquals ("", a.substring (5, 5));
  }

  @Test
  public void testAppendRange ()
  {
    final TextBuffer a = new TextBuffer (0);
    final char [] aSrc = "0123456789".toCharArray ();
    a.append (aSrc, 2, 3);
    assertEquals ("234", a.toString ());
    a.append (aSrc, 0, 0);
    assertEquals ("234", a.toString ());
    // much larger than twice the capacity at once
    final char [] aLarge = new char [1000];
    for (int i = 0; i < aLarge.length; i++)
      aLarge[i] = (char) ('A' + i % 26);
    a.append (aLarge, 0, aLarge.length);
    assertEquals (1003, a.length ());
    assertEquals ("234" + new String (aLarge), a.toString ());
    // exactly filling the array
    final TextBuffer b = new TextBuffer (16);
    b.append ("0123456789abcdef".toCharArray (), 0, 16);
    assertEquals (16, b.getChars ().length);
    b.append ('g');
    assertEquals ("0123456789abcdefg", b.toString ());
  }

  @Test
  public void testAppendCodePoint ()
  {
    final TextBuffer a = new TextBuffer (0);
    a.appendCodePoint ('x');
    a.appendCodePoint (0xFFFD);
    a.appendCodePoint (0x1F600);
    a.appendCodePoint (0x10000);
    a.appendCodePoint (0x10FFFF);
    assertEquals ("x�😀𐀀􏿿", a.toString ());
    assertEquals (8, a.length ());
  }

  @Test
  public void testSetLength ()
  {
    final TextBuffer a = new TextBuffer (0);
    a.append ("abcdef".toCharArray (), 0, 6);
    final char [] aChars = a.getChars ();
    a.setLength (2);
    assertEquals (2, a.length ());
    assertEquals ("ab", a.toString ());
    // the array is neither cleared nor replaced
    assertSame (aChars, a.getChars ());
    assertEquals ('c', a.getChars ()[2]);
    a.append ('X');
    assertEquals ("abX", a.toString ());
    a.setLength (0);
    assertEquals ("", a.toString ());
  }

  @Test
  public void testEnsureCapacity ()
  {
    final TextBuffer a = new TextBuffer (16);
    a.append ("abc".toCharArray (), 0, 3);
    final char [] aOld = a.getChars ();
    a.ensureCapacity (10);
    assertSame (aOld, a.getChars ());
    // grows to at least twice the size
    a.ensureCapacity (17);
    assertEquals (32, a.getChars ().length);
    a.ensureCapacity (100);
    assertEquals (100, a.getChars ().length);
    // the content is kept
    assertEquals ("abc", a.toString ());
  }
}
