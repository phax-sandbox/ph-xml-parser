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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.unittest.property.Generators;
import com.helger.unittest.property.PropertyAssume;
import com.helger.unittest.property.PropertyChecker;

/**
 * Tests of {@link SymbolTable} and {@link XmlName}.
 *
 * @author Philip Helger
 */
public final class SymbolTableTest
{
  @NonNull
  private static XmlName _lookupAt (@NonNull final SymbolTable aTable, @NonNull final String sName, final int nOfs)
  {
    // the name in the middle of a larger buffer
    final char [] aBuf = new char [nOfs + sName.length () + 3];
    Arrays.fill (aBuf, '#');
    sName.getChars (0, sName.length (), aBuf, nOfs);
    return aTable.lookup (aBuf, nOfs, sName.length (), SymbolTable.hash (aBuf, nOfs, sName.length ()));
  }

  @Test
  public void testSameCharactersSameInstance ()
  {
    final SymbolTable aTable = new SymbolTable (16, 100);
    assertEquals (0, aTable.size ());
    final XmlName a1 = aTable.lookup ("abc");
    final XmlName a2 = _lookupAt (aTable, "abc", 5);
    final XmlName a3 = _lookupAt (aTable, "abc", 0);
    assertSame (a1, a2);
    assertSame (a1, a3);
    assertEquals (1, aTable.size ());
    final XmlName b = aTable.lookup ("abd");
    assertNotSame (a1, b);
    assertEquals (2, aTable.size ());
    // prefixes and extensions are different names
    assertNotSame (a1, aTable.lookup ("ab"));
    assertNotSame (a1, aTable.lookup ("abcd"));
    assertEquals (4, aTable.size ());
    // strings are interned
    assertSame ("abc", a1.getQName ());
    assertEquals ("abc", a1.toString ());
  }

  @Test
  public void testHash ()
  {
    // the hash is the one of String
    for (final String s : new String [] { "", "a", "abc", "p:local", "äö", "𐀀" })
    {
      final char [] a = s.toCharArray ();
      assertEquals (s.hashCode (), SymbolTable.hash (a, 0, a.length));
      int h = 0;
      for (final char c : a)
        h = SymbolTable.hashStep (h, c);
      assertEquals (s.hashCode (), h);
    }
    final char [] a = "xxabcxx".toCharArray ();
    assertEquals ("abc".hashCode (), SymbolTable.hash (a, 2, 3));
  }

  @Test
  public void testHashCollisions ()
  {
    // "Aa" and "BB" have the same String hash code, and so do all their concatenations
    final String [] aColliding = { "Aa", "BB", "AaAa", "AaBB", "BBAa", "BBBB" };
    assertEquals ("Aa".hashCode (), "BB".hashCode ());
    assertEquals ("AaAa".hashCode (), "BBBB".hashCode ());
    final SymbolTable aTable = new SymbolTable (16, 100);
    final List <XmlName> aNames = new ArrayList <> ();
    for (final String s : aColliding)
      aNames.add (aTable.lookup (s));
    assertEquals (aColliding.length, aTable.size ());
    for (int i = 0; i < aColliding.length; i++)
    {
      assertEquals (aColliding[i], aNames.get (i).getQName ());
      assertSame (aNames.get (i), aTable.lookup (aColliding[i]));
      for (int j = 0; j < i; j++)
        assertNotSame (aNames.get (i), aNames.get (j));
    }
    assertEquals (aColliding.length, aTable.size ());
  }

  /**
   * @return The <code>2^nBits</code> names of <code>nBits</code> blocks <code>Aa</code> or
   *         <code>BB</code>: they all have the same String hash.
   */
  @NonNull
  private static List <String> _collidingNames (final int nBits)
  {
    final List <String> ret = new ArrayList <> ();
    for (int i = 0; i < 1 << nBits; i++)
    {
      final StringBuilder aSB = new StringBuilder ();
      for (int b = 0; b < nBits; b++)
        aSB.append (((i >> b) & 1) == 0 ? "Aa" : "BB");
      ret.add (aSB.toString ());
    }
    return ret;
  }

  @Test
  public void testCraftedCollisionsSwitchToSeededHash ()
  {
    final List <String> aColliding = _collidingNames (12);
    assertEquals (1, aColliding.stream ().mapToInt (String::hashCode).distinct ().count ());
    final SymbolTable aTable = new SymbolTable (16, 100);
    final Map <String, XmlName> aMap = new HashMap <> ();
    for (final String s : aColliding)
      aMap.put (s, aTable.lookup (s));
    assertTrue (aTable.isSeeded ());
    // 4096 names in one chain without the seeded hash
    assertTrue (Integer.toString (aTable.getLongestChainLength ()),
                aTable.getLongestChainLength () <= SymbolTable.MAX_CHAIN_LENGTH);
    assertEquals (aColliding.size (), aTable.size ());
    // the names keep their identity when the table switches, and later lookups find them
    for (final Map.Entry <String, XmlName> aEntry : aMap.entrySet ())
    {
      assertSame (aEntry.getValue (), aTable.lookup (aEntry.getKey ()));
      assertSame (aEntry.getValue (), _lookupAt (aTable, aEntry.getKey (), 2));
      assertEquals (aEntry.getKey (), aEntry.getValue ().getQName ());
    }
    assertEquals (aColliding.size (), aTable.size ());
    // other names go into the seeded table too
    final XmlName aOther = aTable.lookup ("other");
    assertSame (aOther, _lookupAt (aTable, "other", 4));

    // dropped after the parse: back to the scanner's hash
    aTable.trimAfterParse ();
    assertEquals (0, aTable.size ());
    assertFalse (aTable.isSeeded ());
    assertSame (aTable.lookup ("AaBB"), aTable.lookup ("AaBB"));
  }

  @Test
  public void testSeededTableIsRetained ()
  {
    final List <String> aColliding = _collidingNames (8);
    final SymbolTable aTable = new SymbolTable (16, 1000);
    final List <XmlName> aNames = new ArrayList <> ();
    for (final String s : aColliding)
      aNames.add (aTable.lookup (s));
    assertTrue (aTable.isSeeded ());
    // within the retained size the table and its hash are kept for the next parse
    aTable.trimAfterParse ();
    assertTrue (aTable.isSeeded ());
    for (int i = 0; i < aColliding.size (); i++)
      assertSame (aNames.get (i), aTable.lookup (aColliding.get (i)));
  }

  @Test
  public void testOrdinaryNamesKeepTheScannerHash ()
  {
    final SymbolTable aTable = new SymbolTable (0, 100);
    for (int i = 0; i < 50_000; i++)
      aTable.lookup ("n" + i);
    for (final String s : new String [] { "Aa", "BB", "AaAa", "AaBB", "BBAa", "BBBB" })
      aTable.lookup (s);
    assertFalse (aTable.isSeeded ());
  }

  @Test
  public void testCollidingNamesThroughScanner () throws Exception
  {
    // start and end tags of colliding names must still match (checked by name identity)
    final StringBuilder aSB = new StringBuilder ("<r>");
    for (final String s : _collidingNames (10))
      aSB.append ('<').append (s).append (" ").append (s).append ("='1'></").append (s).append ('>');
    aSB.append ("</r>");
    final SymbolTable aTable = new SymbolTable (16, 100_000);
    final XmlScanner aScanner = new XmlScanner (new XmlParserSettings (), aTable);
    ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source (aSB.toString ()));
    assertTrue (aTable.isSeeded ());
    assertEquals (1 + 1024, aTable.size ());
  }

  @Test
  public void testGrowth ()
  {
    final SymbolTable aTable = new SymbolTable (0, 100);
    final Map <String, XmlName> aMap = new HashMap <> ();
    for (int i = 0; i < 20_000; i++)
    {
      final String s = "n" + i;
      aMap.put (s, aTable.lookup (s));
    }
    assertEquals (20_000, aTable.size ());
    // all names survive the rehashes with their identity
    for (final Map.Entry <String, XmlName> aEntry : aMap.entrySet ())
    {
      assertSame (aEntry.getValue (), aTable.lookup (aEntry.getKey ()));
      assertSame (aEntry.getValue (), _lookupAt (aTable, aEntry.getKey (), 3));
    }
    assertEquals (20_000, aTable.size ());
  }

  @Test
  public void testTrimAfterParse ()
  {
    final SymbolTable aTable = new SymbolTable (16, 3);
    assertEquals (3, aTable.getMaxRetainedSize ());
    final XmlName a = aTable.lookup ("a");
    aTable.lookup ("b");
    aTable.lookup ("c");
    // up to the retained size the table is kept
    aTable.trimAfterParse ();
    assertEquals (3, aTable.size ());
    assertSame (a, aTable.lookup ("a"));

    aTable.lookup ("d");
    assertEquals (4, aTable.size ());
    aTable.trimAfterParse ();
    assertEquals (0, aTable.size ());
    // a new instance after the table was dropped
    final XmlName a2 = aTable.lookup ("a");
    assertNotSame (a, a2);
    assertEquals ("a", a2.getQName ());
    // the strings are still interned, so they stay identical
    assertSame (a.getQName (), a2.getQName ());
    assertEquals (1, aTable.size ());

    // a grown and dropped table works as before
    for (int i = 0; i < 1000; i++)
      aTable.lookup ("x" + i);
    aTable.trimAfterParse ();
    assertEquals (0, aTable.size ());
    for (int i = 0; i < 1000; i++)
      assertSame (aTable.lookup ("y" + i), aTable.lookup ("y" + i));
  }

  @Test
  public void testRetainedSizeBetweenParses () throws Exception
  {
    // small retained size: the names are dropped by reset ()
    final SymbolTable aSmall = new SymbolTable (16, 2);
    final XmlScanner aScanner = new XmlScanner (new XmlParserSettings (), aSmall);
    ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source ("<a><b/><c/></a>"));
    assertEquals (3, aSmall.size ());
    aScanner.reset ();
    assertEquals (0, aSmall.size ());

    // within the retained size the names are kept, the same instances are used again
    final SymbolTable aLarge = new SymbolTable (16, 100);
    final XmlScanner aScanner2 = new XmlScanner (new XmlParserSettings (), aLarge);
    aScanner2.setInput (ScannerTestHelper.source ("<a/>"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner2.next ());
    final XmlName aFirst = aScanner2.getElementName ();
    assertSame (aFirst, aLarge.lookup ("a"));
    aScanner2.reset ();
    aScanner2.setInput (ScannerTestHelper.source ("<a/>"));
    assertEquals (XmlScanner.START_ELEMENT, aScanner2.next ());
    assertSame (aFirst, aScanner2.getElementName ());
  }

  @Test
  public void testFlavourSymbolTables ()
  {
    for (final EParserFlavour e : EParserFlavour.values ())
    {
      final SymbolTable aTable = new SymbolTable (e.getSymbolTableCapacity (), e.getSymbolTableRetained ());
      assertEquals (e.getSymbolTableRetained (), aTable.getMaxRetainedSize ());
    }
  }

  @Test
  public void testXmlNameParts ()
  {
    final SymbolTable aTable = new SymbolTable (16, 100);
    final XmlName a = aTable.lookup ("local");
    assertEquals ("local", a.getQName ());
    assertEquals ("", a.getPrefix ());
    assertEquals ("local", a.getLocalName ());
    assertFalse (a.hasPrefix ());
    assertTrue (a.isValidQName ());
    assertSame (a.getQName (), a.getLocalName ());

    final XmlName p = aTable.lookup ("pre:loc");
    assertEquals ("pre:loc", p.getQName ());
    assertSame ("pre", p.getPrefix ());
    assertSame ("loc", p.getLocalName ());
    assertTrue (p.hasPrefix ());
    assertTrue (p.isValidQName ());

    // the parts are interned, so equal parts of different names are identical
    final XmlName p2 = aTable.lookup ("pre:other");
    assertSame (p.getPrefix (), p2.getPrefix ());
    assertSame (aTable.lookup ("x:loc").getLocalName (), p.getLocalName ());
  }

  @Test
  public void testXmlNameInvalidQNames ()
  {
    final SymbolTable aTable = new SymbolTable (16, 100);
    // valid XML names, but no QNames
    for (final String s : new String [] { "p:", ":a", "a:b:c", "p:1a", "p:-a", "p:.a", "::", "a::b" })
      assertFalse (s, aTable.lookup (s).isValidQName ());

    final XmlName aABC = aTable.lookup ("a:b:c");
    // the split is at the first colon
    assertEquals ("a", aABC.getPrefix ());
    assertEquals ("b:c", aABC.getLocalName ());

    final XmlName aColonFirst = aTable.lookup (":a");
    assertEquals ("", aColonFirst.getPrefix ());
    assertEquals ("a", aColonFirst.getLocalName ());
    assertFalse (aColonFirst.hasPrefix ());

    final XmlName aColonLast = aTable.lookup ("p:");
    assertEquals ("p", aColonLast.getPrefix ());
    assertEquals ("", aColonLast.getLocalName ());
  }

  @Test
  public void testPropertyRandomNames ()
  {
    new PropertyChecker ().forAll (Generators.lists (Generators.strings ("abAB:_-.1ä𐀀", 1, 6), 1, 60),
                                   aNames -> {
                                     final SymbolTable aTable = new SymbolTable (16, 100);
                                     final Map <String, XmlName> aFirst = new HashMap <> ();
                                     for (final String s : aNames)
                                     {
                                       final XmlName aName = aTable.lookup (s);
                                       final XmlName aKnown = aFirst.putIfAbsent (s, aName);
                                       if (aKnown != null)
                                         assertSame (aKnown, aName);
                                       assertEquals (s, aName.getQName ());
                                       final int nColon = s.indexOf (':');
                                       assertEquals (nColon < 0 ? "" : s.substring (0, nColon), aName.getPrefix ());
                                       assertEquals (nColon < 0 ? s : s.substring (nColon + 1), aName.getLocalName ());
                                       assertEquals (aName.getPrefix () + (nColon < 0 ? "" : ":") + aName.getLocalName (),
                                                     aName.getQName ());
                                     }
                                     final Set <String> aDistinct = new LinkedHashSet <> (aNames);
                                     assertEquals (aDistinct.size (), aTable.size ());
                                     for (final String s : aDistinct)
                                       assertSame (aFirst.get (s), _lookupAt (aTable, s, 2));
                                   });
  }

  @Test
  public void testPropertyQNameValidity ()
  {
    // for valid names with a colon, isValidQName is exactly the QName production
    new PropertyChecker ().forAll (Generators.strings ("ab:1-.·", 1, 6), s -> {
      PropertyAssume.that (XmlChars.isName (s, EXmlNameRules.FIFTH_EDITION) && s.indexOf (':') >= 0);
      assertEquals (s,
                    Boolean.valueOf (XmlChars.isQName (s, EXmlNameRules.FIFTH_EDITION)),
                    Boolean.valueOf (new SymbolTable (16, 10).lookup (s).isValidQName ()));
    });
  }
}
