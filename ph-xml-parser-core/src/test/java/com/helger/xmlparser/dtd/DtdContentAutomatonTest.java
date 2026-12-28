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
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.string.StringHelper;
import com.helger.xmlparser.parser.SymbolTable;
import com.helger.xmlparser.parser.XmlName;

/**
 * Tests of {@link DtdContentAutomaton} with content models built from {@link DtdContentParticle}s,
 * including the non-deterministic models that XML 1.0 only discourages.
 *
 * @author Philip Helger
 */
public final class DtdContentAutomatonTest
{
  /**
   * The cases: content model, then pairs of "space separated children" and the expected verdict
   * ("+" for match, "-" for no match).
   */
  private static final String [] [] CASES = { { "(a)", "", "-", "a", "+", "a a", "-", "b", "-" },
                                              { "(a,b,c)", "a b c", "+", "a b", "-", "a c", "-", "a b c c", "-", "", "-" },
                                              { "(a|b|c)", "a", "+", "b", "+", "c", "+", "", "-", "a b", "-" },
                                              { "(a?)", "", "+", "a", "+", "a a", "-" },
                                              { "(a*)", "", "+", "a", "+", "a a a", "+", "b", "-" },
                                              { "(a+)", "", "-", "a", "+", "a a a", "+" },
                                              { "(a)?", "", "+", "a", "+", "a a", "-" },
                                              { "(a)*", "", "+", "a a", "+" },
                                              { "(a)+", "", "-", "a a", "+" },
                                              { "(a,b?,c*,d+)", "a d", "+", "a b c c d d", "+", "a b b d", "-", "a c b d", "-", "a b c", "-" },
                                              { "(a,(b|c)*,d?)+",
                                                "a",
                                                "+",
                                                "a b c d",
                                                "+",
                                                "a d a",
                                                "+",
                                                "a d d",
                                                "-",
                                                "d",
                                                "-",
                                                "a c b a b",
                                                "+",
                                                "",
                                                "-" },
                                              { "(((a)))", "a", "+", "", "-" },
                                              { "((a,b)|(c,d))", "a b", "+", "c d", "+", "a d", "-", "a", "-" },
                                              { "((a|b),(c|d))*", "", "+", "a c b d", "+", "a c b", "-" },
                                              { "((a*)*)", "", "+", "a a a", "+" },
                                              { "((a?)+)", "", "+", "a a", "+" },
                                              { "((a+)?)", "", "+", "a a", "+" },
                                              { "((a|b?),c)", "c", "+", "a c", "+", "b c", "+", "a b c", "-" },
                                              { "((a?,b?)+,c)", "c", "+", "a a b b a c", "+", "b a c", "+" },
                                              // non-deterministic models
                                              { "((a,b)|(a,c))", "a b", "+", "a c", "+", "a", "-", "a b c", "-", "a a", "-" },
                                              { "(a?,a)", "a", "+", "a a", "+", "", "-", "a a a", "-" },
                                              { "(a*,a)", "a", "+", "a a a a", "+", "", "-" },
                                              { "((a|b)*,a,(a|b))", "a a", "+", "a b", "+", "b a b", "+", "b b a a", "+", "a", "-", "b b a", "-" },
                                              { "((a,b)*,a)", "a", "+", "a b a", "+", "a b", "-", "a b a b a", "+" },
                                              { "((a,b,c)|(a,b,d)|(a,e))", "a b c", "+", "a b d", "+", "a e", "+", "a b e", "-" },
                                              { "((a|a),b)", "a b", "+", "a", "-" } };

  @NonNull
  private static List <String> _split (@NonNull final String s)
  {
    return s.isEmpty () ? new ArrayList <> () : StringHelper.getExploded (' ', s);
  }

  @Test
  public void testCases ()
  {
    final ContentModelHelper aHelper = new ContentModelHelper (new SymbolTable (16, 1024));
    for (final String [] aCase : CASES)
    {
      final DtdContentParticle aModel = aHelper.parse (aCase[0]);
      final DtdContentAutomaton aAutomaton = new DtdContentAutomaton (aModel);
      final Pattern aRegex = Pattern.compile (ContentModelHelper.toRegex (aModel));
      for (int i = 1; i < aCase.length; i += 2)
      {
        final List <String> aChildren = _split (aCase[i]);
        final boolean bExpected = aCase[i + 1].equals ("+");
        final String sMsg = aCase[0] + " with [" + aCase[i] + "]";
        assertEquals (sMsg, Boolean.valueOf (bExpected),
                      Boolean.valueOf (ContentModelHelper.matches (aAutomaton, aHelper.names (aChildren))));
        // the expectation itself is checked against a regular expression
        assertEquals (sMsg, Boolean.valueOf (bExpected), Boolean.valueOf (aRegex.matcher (String.join ("", aChildren)).matches ()));
      }
    }
  }

  @Test
  public void testRepeatedUseGivesTheSameResults ()
  {
    final ContentModelHelper aHelper = new ContentModelHelper (new SymbolTable (16, 1024));
    for (final String [] aCase : CASES)
    {
      final DtdContentAutomaton aAutomaton = new DtdContentAutomaton (aHelper.parse (aCase[0]));
      // first run: fills the transition cache; remember the states
      final List <int []> aFirstRun = new ArrayList <> ();
      for (int i = 1; i < aCase.length; i += 2)
      {
        final List <XmlName> aNames = aHelper.names (_split (aCase[i]));
        final int [] aStates = new int [aNames.size () + 1];
        int nState = DtdContentAutomaton.START;
        aStates[0] = nState;
        for (int j = 0; j < aNames.size (); j++)
        {
          nState = aAutomaton.next (nState, aNames.get (j));
          aStates[j + 1] = nState;
        }
        aFirstRun.add (aStates);
      }
      // second and third run (in reverse order of the cases): the cached transitions must give the
      // same states and verdicts
      for (int nRun = 0; nRun < 2; nRun++)
        for (int i = aCase.length - 2; i >= 1; i -= 2)
        {
          final List <XmlName> aNames = aHelper.names (_split (aCase[i]));
          final int [] aStates = aFirstRun.get ((i - 1) / 2);
          int nState = DtdContentAutomaton.START;
          for (int j = 0; j < aNames.size (); j++)
          {
            nState = aAutomaton.next (nState, aNames.get (j));
            assertEquals (aCase[0] + " with [" + aCase[i] + "] at " + j, aStates[j + 1], nState);
          }
          assertEquals (aCase[0] + " with [" + aCase[i] + "]",
                        Boolean.valueOf (aCase[i + 1].equals ("+")),
                        Boolean.valueOf (aAutomaton.isFinal (nState)));
        }
    }
  }

  @Test
  public void testFreshAndWarmAutomatonAgree ()
  {
    // a warm automaton (all cases run before) and a fresh one per sequence must agree
    final ContentModelHelper aHelper = new ContentModelHelper (new SymbolTable (16, 1024));
    for (final String [] aCase : CASES)
    {
      final DtdContentParticle aModel = aHelper.parse (aCase[0]);
      final DtdContentAutomaton aWarm = new DtdContentAutomaton (aModel);
      for (int i = 1; i < aCase.length; i += 2)
        ContentModelHelper.matches (aWarm, aHelper.names (_split (aCase[i])));
      for (int i = 1; i < aCase.length; i += 2)
      {
        final List <XmlName> aNames = aHelper.names (_split (aCase[i]));
        assertEquals (Boolean.valueOf (ContentModelHelper.matches (new DtdContentAutomaton (aModel), aNames)),
                      Boolean.valueOf (ContentModelHelper.matches (aWarm, aNames)));
      }
    }
  }

  @Test
  public void testErrorState ()
  {
    final ContentModelHelper aHelper = new ContentModelHelper (new SymbolTable (16, 1024));
    final DtdContentAutomaton aAutomaton = new DtdContentAutomaton (aHelper.parse ("(a,b)"));
    final XmlName aA = aHelper.names (List.of ("a")).get (0);
    final XmlName aB = aHelper.names (List.of ("b")).get (0);
    // b is not allowed first
    assertEquals (DtdContentAutomaton.ERROR, aAutomaton.next (DtdContentAutomaton.START, aB));
    // the error state is absorbing
    assertEquals (DtdContentAutomaton.ERROR, aAutomaton.next (DtdContentAutomaton.ERROR, aA));
    assertEquals (DtdContentAutomaton.ERROR, aAutomaton.next (-5, aA));
    assertFalse (aAutomaton.isFinal (DtdContentAutomaton.ERROR));
    assertTrue (aAutomaton.getExpected (DtdContentAutomaton.ERROR).isEmpty ());
    // a name that does not occur in the model
    final XmlName aZ = aHelper.names (List.of ("z")).get (0);
    assertEquals (DtdContentAutomaton.ERROR, aAutomaton.next (DtdContentAutomaton.START, aZ));
    // a regular transition never gives the start state
    final int nAfterA = aAutomaton.next (DtdContentAutomaton.START, aA);
    assertNotEquals (DtdContentAutomaton.START, nAfterA);
    assertNotEquals (DtdContentAutomaton.ERROR, nAfterA);
    assertFalse (aAutomaton.isFinal (nAfterA));
    assertTrue (aAutomaton.isFinal (aAutomaton.next (nAfterA, aB)));
  }

  @Test
  public void testStartState ()
  {
    final ContentModelHelper aHelper = new ContentModelHelper (new SymbolTable (16, 1024));
    assertTrue (new DtdContentAutomaton (aHelper.parse ("(a*)")).isFinal (DtdContentAutomaton.START));
    assertTrue (new DtdContentAutomaton (aHelper.parse ("(a?,b*)")).isFinal (DtdContentAutomaton.START));
    assertTrue (new DtdContentAutomaton (aHelper.parse ("(a|b?)")).isFinal (DtdContentAutomaton.START));
    assertFalse (new DtdContentAutomaton (aHelper.parse ("(a?,b)")).isFinal (DtdContentAutomaton.START));
    assertFalse (new DtdContentAutomaton (aHelper.parse ("(a+)")).isFinal (DtdContentAutomaton.START));
  }

  @Test
  public void testNamesAreComparedByIdentity ()
  {
    // the automaton works on the interned names of one symbol table
    final ContentModelHelper aHelper = new ContentModelHelper (new SymbolTable (16, 1024));
    final DtdContentAutomaton aAutomaton = new DtdContentAutomaton (aHelper.parse ("(a)"));
    final XmlName aOther = new SymbolTable (16, 1024).lookup ("a");
    assertEquals (DtdContentAutomaton.ERROR, aAutomaton.next (DtdContentAutomaton.START, aOther));
    assertTrue (ContentModelHelper.matches (aAutomaton, aHelper.names (List.of ("a"))));
  }

  @Test
  public void testGetExpected ()
  {
    final ContentModelHelper aHelper = new ContentModelHelper (new SymbolTable (16, 1024));
    final DtdContentAutomaton aAutomaton = new DtdContentAutomaton (aHelper.parse ("(a,(b|c)*,d)"));
    assertEquals ("[a]", aAutomaton.getExpected (DtdContentAutomaton.START).toString ());
    final int nAfterA = ContentModelHelper.run (aAutomaton, aHelper.names (List.of ("a")));
    assertEquals ("[b, c, d]", aAutomaton.getExpected (nAfterA).toString ());
    final int nAfterAB = ContentModelHelper.run (aAutomaton, aHelper.names (List.of ("a", "b")));
    assertEquals ("[b, c, d]", aAutomaton.getExpected (nAfterAB).toString ());
    final int nEnd = ContentModelHelper.run (aAutomaton, aHelper.names (List.of ("a", "d")));
    assertTrue (aAutomaton.isFinal (nEnd));
    assertEquals ("[]", aAutomaton.getExpected (nEnd).toString ());

    // a name occurring at several positions is listed once
    final DtdContentAutomaton aNonDet = new DtdContentAutomaton (aHelper.parse ("((a,b)|(a,c)|b)"));
    assertEquals ("[a, b]", aNonDet.getExpected (DtdContentAutomaton.START).toString ());
    final int nAfterA2 = aNonDet.next (DtdContentAutomaton.START, aHelper.names (List.of ("a")).get (0));
    assertEquals ("[b, c]", aNonDet.getExpected (nAfterA2).toString ());
  }

  @Test
  public void testNonDeterministicModelSharesStates ()
  {
    // ((a,b)|(a,c)): after 'a' both positions are active in one deterministic state
    final ContentModelHelper aHelper = new ContentModelHelper (new SymbolTable (16, 1024));
    final DtdContentAutomaton aAutomaton = new DtdContentAutomaton (aHelper.parse ("((a,b)|(a,c))"));
    final List <XmlName> aAB = aHelper.names (List.of ("a", "b"));
    final List <XmlName> aAC = aHelper.names (List.of ("a", "c"));
    final int nAfterA1 = aAutomaton.next (DtdContentAutomaton.START, aAB.get (0));
    final int nAfterA2 = aAutomaton.next (DtdContentAutomaton.START, aAC.get (0));
    assertEquals (nAfterA1, nAfterA2);
    assertTrue (aAutomaton.isFinal (aAutomaton.next (nAfterA1, aAB.get (1))));
    assertTrue (aAutomaton.isFinal (aAutomaton.next (nAfterA1, aAC.get (1))));
  }
}
