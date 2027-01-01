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

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsImmutableObject;
import com.helger.xmlparser.parser.StringSplitHelper;
import com.helger.xmlparser.parser.EXmlNameRules;
import com.helger.xmlparser.parser.XmlChars;

/**
 * A parsed XPointer (XPointer Framework) restricted to what a streaming processor can evaluate: a
 * shorthand pointer and pointer parts of the <code>element()</code> scheme. Parts of other schemes
 * are skipped as the framework requires of a processor that does not support them; their names are
 * kept for a warning.
 *
 * @author Philip Helger
 */
@Immutable
final class XPointer
{
  /**
   * One evaluable pointer part: an element identified by ID, by a child sequence from the document
   * element, or by a child sequence from the element with an ID.
   */
  @Immutable
  static final class Part
  {
    private final String m_sID;
    private final int [] m_aChildSequence;

    Part (@Nullable final String sID, final int @NonNull [] aChildSequence)
    {
      m_sID = sID;
      m_aChildSequence = aChildSequence.clone ();
    }

    /**
     * @return The ID the part starts from, or <code>null</code> if it starts at the document
     *         (child sequence starting with the document element)
     */
    @Nullable
    String getID ()
    {
      return m_sID;
    }

    /**
     * @return The number of element child positions to follow. 0 for an ID only.
     */
    @Nonnegative
    int getChildSequenceLength ()
    {
      return m_aChildSequence.length;
    }

    /**
     * @param nIndex
     *        The index in the child sequence. Must be &ge; 0 and &lt; {@link #getChildSequenceLength()}.
     * @return The 1-based element child position at the index
     */
    int getChildSequenceAt (@Nonnegative final int nIndex)
    {
      return m_aChildSequence[nIndex];
    }
  }

  private final List <Part> m_aParts;
  private final List <String> m_aUnsupportedSchemes;

  private XPointer (@NonNull final List <Part> aParts, @NonNull final List <String> aUnsupportedSchemes)
  {
    m_aParts = List.copyOf (aParts);
    m_aUnsupportedSchemes = List.copyOf (aUnsupportedSchemes);
  }

  /**
   * @return The evaluable parts in the order of the pointer: the first one that identifies an element
   *         wins. May be empty if all parts were of unsupported schemes.
   */
  @NonNull
  @ReturnsImmutableObject
  List <Part> getParts ()
  {
    return m_aParts;
  }

  /**
   * @return The names of the schemes of the skipped parts (other than <code>xmlns</code>, which
   *         only matters for schemes that use namespace prefixes)
   */
  @NonNull
  @ReturnsImmutableObject
  List <String> getUnsupportedSchemes ()
  {
    return m_aUnsupportedSchemes;
  }

  /**
   * Parses the scheme data of <code>element()</code>: <code>NCName ChildSequence?</code> or
   * <code>ChildSequence</code> with <code>ChildSequence ::= ('/' [1-9] [0-9]*)+</code>.
   *
   * @return <code>null</code> if the data does not match: the part then identifies nothing
   */
  @Nullable
  private static Part _parseElementSchemeData (@NonNull final String sData)
  {
    final int nSlash = sData.indexOf ('/');
    final String sID = nSlash < 0 ? sData : sData.substring (0, nSlash);
    if (!sID.isEmpty () && !XmlChars.isNCName (sID, EXmlNameRules.FIFTH_EDITION))
      return null;
    if (nSlash < 0)
      return sID.isEmpty () ? null : new Part (sID, new int [0]);
    final String [] aSteps = StringSplitHelper.getExploded ('/', sData.substring (nSlash + 1));
    final int [] aSequence = new int [aSteps.length];
    for (int i = 0; i < aSteps.length; i++)
    {
      final String sStep = aSteps[i];
      if (sStep.isEmpty () || sStep.length () > 9 || sStep.charAt (0) == '0')
        return null;
      int n = 0;
      for (int j = 0; j < sStep.length (); j++)
      {
        final char c = sStep.charAt (j);
        if (c < '0' || c > '9')
          return null;
        n = n * 10 + (c - '0');
      }
      aSequence[i] = n;
    }
    return new Part (sID.isEmpty () ? null : sID, aSequence);
  }

  /**
   * Parses a pointer.
   *
   * @param sPointer
   *        The value of the <code>xpointer</code> attribute. May not be <code>null</code>.
   * @return <code>null</code> if the pointer is not syntactically valid by the XPointer Framework
   */
  @Nullable
  static XPointer parse (@NonNull final String sPointer)
  {
    final List <Part> aParts = new ArrayList <> ();
    final List <String> aUnsupported = new ArrayList <> ();
    if (XmlChars.isNCName (sPointer, EXmlNameRules.FIFTH_EDITION))
    {
      // shorthand pointer: the element with this ID
      aParts.add (new Part (sPointer, new int [0]));
      return new XPointer (aParts, aUnsupported);
    }
    final int nLen = sPointer.length ();
    int i = 0;
    // SchemeBased ::= PointerPart (S? PointerPart)*
    while (true)
    {
      final int nOpen = sPointer.indexOf ('(', i);
      if (nOpen < 0)
        return null;
      final String sScheme = sPointer.substring (i, nOpen);
      if (!XmlChars.isQName (sScheme, EXmlNameRules.FIFTH_EDITION))
        return null;
      // SchemeData: balanced parentheses, with ^ escaping ( ) and ^
      final StringBuilder aData = new StringBuilder ();
      int nNesting = 1;
      i = nOpen + 1;
      while (true)
      {
        if (i >= nLen)
          return null;
        final char c = sPointer.charAt (i++);
        if (c == '^')
        {
          if (i >= nLen)
            return null;
          final char cEscaped = sPointer.charAt (i++);
          if (cEscaped != '(' && cEscaped != ')' && cEscaped != '^')
            return null;
          aData.append (cEscaped);
          continue;
        }
        if (c == '(')
          nNesting++;
        else
          if (c == ')' && --nNesting == 0)
            break;
        aData.append (c);
      }
      switch (sScheme)
      {
        case "element":
        {
          final Part aPart = _parseElementSchemeData (aData.toString ());
          // data the scheme does not accept makes the part fail, not the pointer
          if (aPart != null)
            aParts.add (aPart);
          break;
        }
        case "xmlns":
          // only binds prefixes for the following parts; none of the supported schemes uses them
          break;
        default:
          aUnsupported.add (sScheme);
          break;
      }
      if (i == nLen)
        break;
      while (i < nLen && XmlChars.isWS (sPointer.charAt (i)))
        i++;
      if (i == nLen)
        return null;
    }
    return new XPointer (aParts, aUnsupported);
  }
}
