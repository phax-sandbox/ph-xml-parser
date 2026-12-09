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

import java.util.List;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyAssume;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.parser.SymbolTable;

/**
 * Property based tests of {@link DtdContentAutomaton}: for random content models (deterministic or
 * not) and random sequences of child elements, the verdict of the automaton equals the verdict of
 * a regular expression built from the same model.
 *
 * @author Philip Helger
 */
public final class DtdContentAutomatonPropertyTest
{
  private static final String NAMES = "abc";
  private static final String OCCURRENCES = "?*+";
  /**
   * The maximum number of character accesses of one regular expression match. Nested quantifiers
   * make the backtracking of java.util.regex exponential; such rare samples are discarded.
   */
  private static final long MAX_REGEX_STEPS = 200_000;

  /**
   * Random children content models over the names a, b and c, e.g. <code>(a,(b|c)*,a?)+</code>.
   * Also used by the SAX validation property test.
   */
  public static final IGenerator <String> MODELS = aChoices -> {
    final StringBuilder aSB = new StringBuilder ();
    _appendGroupRecursive (aChoices, 3, aSB);
    return aSB.toString ();
  };

  /** Random sequences of child element names */
  public static final IGenerator <List <String>> CHILDREN = Generators.lists (Generators.of ("a", "b", "c"), 0, 8);

  /** Thrown when a regular expression match takes too many steps */
  private static final class RegexBudgetExceededException extends RuntimeException
  {
    RegexBudgetExceededException ()
    {
      super ("Too many steps");
    }
  }

  /** A character sequence that limits the number of character accesses */
  private static final class BoundedCharSequence implements CharSequence
  {
    private final String m_sText;
    private long m_nAccesses;

    BoundedCharSequence (@NonNull final String sText)
    {
      m_sText = sText;
    }

    public int length ()
    {
      return m_sText.length ();
    }

    public char charAt (final int nIndex)
    {
      if (++m_nAccesses > MAX_REGEX_STEPS)
        throw new RegexBudgetExceededException ();
      return m_sText.charAt (nIndex);
    }

    public CharSequence subSequence (final int nStart, final int nEnd)
    {
      return m_sText.subSequence (nStart, nEnd);
    }

    @Override
    public String toString ()
    {
      return m_sText;
    }
  }

  private static void _appendOccurrence (@NonNull final ChoiceSequence aChoices, @NonNull final StringBuilder aSB)
  {
    final int nOcc = (int) aChoices.draw (3);
    if (nOcc > 0)
      aSB.append (OCCURRENCES.charAt (nOcc - 1));
  }

  private static void _appendGroupRecursive (@NonNull final ChoiceSequence aChoices,
                                             final int nDepth,
                                             @NonNull final StringBuilder aSB)
  {
    final char cSep = aChoices.draw (1) == 0 ? ',' : '|';
    final int nCount = 1 + (int) aChoices.draw (2);
    aSB.append ('(');
    for (int i = 0; i < nCount; i++)
    {
      if (i > 0)
        aSB.append (cSep);
      if (nDepth > 0 && aChoices.draw (3) == 3)
        _appendGroupRecursive (aChoices, nDepth - 1, aSB);
      else
      {
        aSB.append (NAMES.charAt ((int) aChoices.draw (NAMES.length () - 1)));
        _appendOccurrence (aChoices, aSB);
      }
    }
    aSB.append (')');
    _appendOccurrence (aChoices, aSB);
  }

  /**
   * Matches with a limited number of steps. If the limit is exceeded, the current sample of the
   * property check is discarded.
   *
   * @param aRegex
   *        The regular expression
   * @param sInput
   *        The input
   * @return <code>true</code> if the complete input matches
   */
  public static boolean regexMatches (@NonNull final Pattern aRegex, @NonNull final String sInput)
  {
    try
    {
      return aRegex.matcher (new BoundedCharSequence (sInput)).matches ();
    }
    catch (final RegexBudgetExceededException ex)
    {
      PropertyAssume.that (false);
      return false;
    }
  }

  @Test
  public void testSameVerdictAsRegex ()
  {
    new PropertyChecker ().forAll (MODELS, CHILDREN, (sModel, aChildren) -> {
      final ContentModelHelper aHelper = new ContentModelHelper (new SymbolTable (16, 1024));
      final DtdContentParticle aCP = aHelper.parse (sModel);
      final boolean bExpected = regexMatches (Pattern.compile (ContentModelHelper.toRegex (aCP)), String.join ("", aChildren));
      final boolean bActual = ContentModelHelper.matches (new DtdContentAutomaton (aCP), aHelper.names (aChildren));
      assertEquals (sModel + " " + aChildren, Boolean.valueOf (bExpected), Boolean.valueOf (bActual));
    });
  }

  @Test
  public void testSameVerdictAsRegexWithReusedAutomaton ()
  {
    // one automaton for many sequences: the lazily determinised states are reused
    new PropertyChecker ().forAll (MODELS, Generators.lists (CHILDREN, 1, 12), (sModel, aAllChildren) -> {
      final ContentModelHelper aHelper = new ContentModelHelper (new SymbolTable (16, 1024));
      final DtdContentParticle aCP = aHelper.parse (sModel);
      final Pattern aRegex = Pattern.compile (ContentModelHelper.toRegex (aCP));
      final DtdContentAutomaton aAutomaton = new DtdContentAutomaton (aCP);
      for (int nRun = 0; nRun < 2; nRun++)
        for (final List <String> aChildren : aAllChildren)
        {
          final boolean bExpected = regexMatches (aRegex, String.join ("", aChildren));
          final boolean bActual = ContentModelHelper.matches (aAutomaton, aHelper.names (aChildren));
          assertEquals (sModel + " " + aChildren + " run " + nRun, Boolean.valueOf (bExpected), Boolean.valueOf (bActual));
        }
    });
  }

  @Test
  public void testToStringRoundTrip ()
  {
    // the model string as DeclHandler reports it is the text it was built from
    new PropertyChecker ().forAll (MODELS, sModel -> {
      final ContentModelHelper aHelper = new ContentModelHelper (new SymbolTable (16, 1024));
      assertEquals (sModel, aHelper.parse (sModel).toString ());
    });
  }
}
