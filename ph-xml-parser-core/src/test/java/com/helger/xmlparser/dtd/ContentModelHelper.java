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

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;

import com.helger.xmlparser.parser.SymbolTable;
import com.helger.xmlparser.parser.XmlName;

/**
 * Test helper: builds {@link DtdContentParticle} trees from the text of a children content model
 * (e.g. <code>(a,(b|c)*,d?)</code>) in the same way as the DTD scanner does (a name with its
 * occurrence indicator becomes a name particle; every parenthesised group becomes a sequence or
 * a choice, a group with a single item a sequence), runs an automaton over a list of element names
 * and converts a model into an equivalent regular expression.
 *
 * @author Philip Helger
 */
final class ContentModelHelper
{
  private final SymbolTable m_aSymbols;
  private String m_sText;
  private int m_nPos;

  ContentModelHelper (@NonNull final SymbolTable aSymbols)
  {
    m_aSymbols = aSymbols;
  }

  private char _peek ()
  {
    return m_nPos < m_sText.length () ? m_sText.charAt (m_nPos) : 0;
  }

  private void _skipWS ()
  {
    while (m_nPos < m_sText.length () && Character.isWhitespace (m_sText.charAt (m_nPos)))
      m_nPos++;
  }

  private char _scanOccurrence ()
  {
    final char c = _peek ();
    if (c == '?' || c == '*' || c == '+')
    {
      m_nPos++;
      return c;
    }
    return 0;
  }

  @NonNull
  private DtdContentParticle _scanGroupRecursive ()
  {
    // after '('
    final List <DtdContentParticle> aItems = new ArrayList <> ();
    char cSep = 0;
    while (true)
    {
      _skipWS ();
      final DtdContentParticle aItem;
      if (_peek () == '(')
      {
        m_nPos++;
        aItem = _scanGroupRecursive ();
      }
      else
      {
        final int nStart = m_nPos;
        while (m_nPos < m_sText.length () && "(),|?*+ ".indexOf (m_sText.charAt (m_nPos)) < 0)
          m_nPos++;
        if (m_nPos == nStart)
          throw new IllegalArgumentException ("Name expected at " + nStart + " in " + m_sText);
        aItem = new DtdContentParticle (DtdContentParticle.KIND_NAME,
                                        m_aSymbols.lookup (m_sText.substring (nStart, m_nPos)));
        aItem.setOccurrence (_scanOccurrence ());
      }
      aItems.add (aItem);
      _skipWS ();
      final char c = _peek ();
      m_nPos++;
      if (c == ')')
        break;
      if (c != ',' && c != '|')
        throw new IllegalArgumentException ("Unexpected '" + c + "' in " + m_sText);
      if (cSep != 0 && cSep != c)
        throw new IllegalArgumentException ("Mixed separators in " + m_sText);
      cSep = c;
    }
    final DtdContentParticle ret = new DtdContentParticle (cSep == '|' ? DtdContentParticle.KIND_CHOICE
                                                                       : DtdContentParticle.KIND_SEQ,
                                                           null);
    for (final DtdContentParticle aItem : aItems)
      ret.addChild (aItem);
    ret.setOccurrence (_scanOccurrence ());
    return ret;
  }

  /**
   * @param sModel
   *        A children content model, starting with '('
   * @return The root particle
   */
  @NonNull
  DtdContentParticle parse (@NonNull final String sModel)
  {
    m_sText = sModel;
    m_nPos = 0;
    _skipWS ();
    if (_peek () != '(')
      throw new IllegalArgumentException ("'(' expected: " + sModel);
    m_nPos++;
    final DtdContentParticle ret = _scanGroupRecursive ();
    _skipWS ();
    if (m_nPos != sModel.length ())
      throw new IllegalArgumentException ("Trailing text in " + sModel);
    return ret;
  }

  /**
   * @param aNames
   *        Element names
   * @return The names from the symbol table of this helper
   */
  @NonNull
  List <XmlName> names (@NonNull final List <String> aNames)
  {
    final List <XmlName> ret = new ArrayList <> ();
    for (final String s : aNames)
      ret.add (m_aSymbols.lookup (s));
    return ret;
  }

  /**
   * @param aAutomaton
   *        The automaton
   * @param aNames
   *        The child element names
   * @return The state after the names ({@link DtdContentAutomaton#ERROR} if not matched)
   */
  static int run (@NonNull final DtdContentAutomaton aAutomaton, @NonNull final List <XmlName> aNames)
  {
    int nState = DtdContentAutomaton.START;
    for (final XmlName aName : aNames)
      nState = aAutomaton.next (nState, aName);
    return nState;
  }

  /**
   * @param aAutomaton
   *        The automaton
   * @param aNames
   *        The child element names
   * @return <code>true</code> if the complete sequence of names matches
   */
  static boolean matches (@NonNull final DtdContentAutomaton aAutomaton, @NonNull final List <XmlName> aNames)
  {
    return aAutomaton.isFinal (run (aAutomaton, aNames));
  }

  private static void _appendRegexRecursive (@NonNull final DtdContentParticle aCP, @NonNull final StringBuilder aSB)
  {
    if (aCP.getKind () == DtdContentParticle.KIND_NAME)
    {
      final String sName = aCP.getName ().getQName ();
      if (sName.length () != 1)
        throw new IllegalArgumentException ("Only one letter names can be converted: " + sName);
      aSB.append ("(?:").append (sName).append (')');
    }
    else
    {
      aSB.append ("(?:");
      final List <DtdContentParticle> aChildren = aCP.getChildren ();
      for (int i = 0; i < aChildren.size (); i++)
      {
        if (i > 0 && aCP.getKind () == DtdContentParticle.KIND_CHOICE)
          aSB.append ('|');
        _appendRegexRecursive (aChildren.get (i), aSB);
      }
      aSB.append (')');
    }
    if (aCP.getOccurrence () != 0)
      aSB.append (aCP.getOccurrence ());
  }

  /**
   * @param aCP
   *        A content particle whose names are all single letters
   * @return A regular expression (java.util.regex) over the letters that matches the same
   *         sequences
   */
  @NonNull
  static String toRegex (@NonNull final DtdContentParticle aCP)
  {
    final StringBuilder aSB = new StringBuilder ();
    _appendRegexRecursive (aCP, aSB);
    return aSB.toString ();
  }
}
