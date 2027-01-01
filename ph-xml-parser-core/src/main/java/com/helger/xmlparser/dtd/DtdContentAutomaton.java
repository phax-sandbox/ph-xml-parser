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
import java.util.BitSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.xmlparser.parser.XmlName;

/**
 * The automaton of an element content model: a Glushkov position automaton, made deterministic on
 * demand (subset construction of the states actually reached, cached). Non-deterministic content
 * models (which XML 1.0 only discourages for compatibility) are matched correctly as well.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class DtdContentAutomaton
{
  /** The start state */
  public static final int START = 0;
  /** The error state: the content does not match */
  public static final int ERROR = -1;

  // Glushkov positions: one per name occurrence in the content model (index = position)
  private final XmlName [] m_aSymbols;
  private final BitSet [] m_aFollow;
  private final BitSet m_aFirst;
  private final BitSet m_aLast;
  private final boolean m_bNullable;
  // Position counter, only used while the automaton is built
  private int m_nNextPosition;

  // DFA states: index = state ID; state 0 is the start
  private final List <BitSet> m_aStates = new ArrayList <> ();
  private final Map <BitSet, Integer> m_aStateIDs = new HashMap <> ();
  private final List <Map <XmlName, Integer>> m_aTransitions = new ArrayList <> ();
  private final List <Boolean> m_aFinal = new ArrayList <> ();

  @NotThreadSafe
  private static final class Info
  {
    boolean m_bNullable;
    BitSet m_aFirst = new BitSet ();
    BitSet m_aLast = new BitSet ();
  }

  /**
   * @param aRoot
   *        The root particle of an element content model
   */
  public DtdContentAutomaton (@NonNull final DtdContentParticle aRoot)
  {
    final List <XmlName> aSymbols = new ArrayList <> ();
    _collectSymbolsRecursive (aRoot, aSymbols);
    m_aSymbols = aSymbols.toArray (new XmlName [0]);
    m_aFollow = new BitSet [m_aSymbols.length];
    for (int i = 0; i < m_aFollow.length; i++)
      m_aFollow[i] = new BitSet ();
    final Info aRootInfo = _analyseRecursive (aRoot);
    m_aFirst = aRootInfo.m_aFirst;
    m_aLast = aRootInfo.m_aLast;
    m_bNullable = aRootInfo.m_bNullable;

    // start state: it has no position set of its own, next () takes its candidates from m_aFirst
    m_aStates.add (null);
    m_aTransitions.add (new IdentityHashMap <> ());
    m_aFinal.add (Boolean.valueOf (m_bNullable));
  }

  private static void _collectSymbolsRecursive (@NonNull final DtdContentParticle aCP,
                                                @NonNull final List <XmlName> aSymbols)
  {
    // Must visit the names in the same order as _analyseRecursive numbers the positions
    if (aCP.getKind () == DtdContentParticle.KIND_NAME)
      aSymbols.add (aCP.getName ());
    else
      for (final DtdContentParticle aChild : aCP.getChildren ())
        _collectSymbolsRecursive (aChild, aSymbols);
  }

  private static void _addFollow (@NonNull final BitSet [] aFollow, @NonNull final BitSet aFrom, @NonNull final BitSet aTo)
  {
    for (int i = aFrom.nextSetBit (0); i >= 0; i = aFrom.nextSetBit (i + 1))
      aFollow[i].or (aTo);
  }

  @NonNull
  private Info _analyseRecursive (@NonNull final DtdContentParticle aCP)
  {
    final Info ret = new Info ();
    switch (aCP.getKind ())
    {
      case DtdContentParticle.KIND_NAME:
      {
        final int nPos = m_nNextPosition++;
        ret.m_aFirst.set (nPos);
        ret.m_aLast.set (nPos);
        ret.m_bNullable = false;
        break;
      }
      case DtdContentParticle.KIND_SEQ:
      {
        ret.m_bNullable = true;
        for (final DtdContentParticle aChild : aCP.getChildren ())
        {
          final Info aChildInfo = _analyseRecursive (aChild);
          // follow(last so far) += first(child)
          _addFollow (m_aFollow, ret.m_aLast, aChildInfo.m_aFirst);
          // A child contributes to first only while everything before it may be empty
          if (ret.m_bNullable)
            ret.m_aFirst.or (aChildInfo.m_aFirst);
          // A non-nullable child replaces last; a nullable one leaves the earlier last positions valid
          if (aChildInfo.m_bNullable)
            ret.m_aLast.or (aChildInfo.m_aLast);
          else
            ret.m_aLast = (BitSet) aChildInfo.m_aLast.clone ();
          ret.m_bNullable &= aChildInfo.m_bNullable;
        }
        break;
      }
      case DtdContentParticle.KIND_CHOICE:
      {
        ret.m_bNullable = false;
        for (final DtdContentParticle aChild : aCP.getChildren ())
        {
          final Info aChildInfo = _analyseRecursive (aChild);
          ret.m_aFirst.or (aChildInfo.m_aFirst);
          ret.m_aLast.or (aChildInfo.m_aLast);
          ret.m_bNullable |= aChildInfo.m_bNullable;
        }
        break;
      }
      default:
        throw new IllegalStateException ();
    }
    final char cOcc = aCP.getOccurrence ();
    // Repetition: after the last position of the particle its first position may follow again
    if (cOcc == '*' || cOcc == '+')
      _addFollow (m_aFollow, ret.m_aLast, ret.m_aFirst);
    if (cOcc == '*' || cOcc == '?')
      ret.m_bNullable = true;
    return ret;
  }

  private int _getOrCreateState (@NonNull final BitSet aSet)
  {
    // Subset construction: equal position sets share one DFA state; a state is final if it contains
    // a last position
    final Integer aID = m_aStateIDs.get (aSet);
    if (aID != null)
      return aID.intValue ();
    final int nID = m_aStates.size ();
    m_aStates.add (aSet);
    m_aStateIDs.put (aSet, Integer.valueOf (nID));
    m_aTransitions.add (new IdentityHashMap <> ());
    m_aFinal.add (Boolean.valueOf (aSet.intersects (m_aLast)));
    return nID;
  }

  /**
   * @param nState
   *        The current state
   * @param aName
   *        The name of the next child element
   * @return The next state or {@link #ERROR} if the element is not allowed here.
   */
  public int next (final int nState, @NonNull final XmlName aName)
  {
    if (nState < 0)
      return ERROR;
    // Transitions are determinised lazily and cached per state, ERROR included; the maps are
    // identity based because names are interned in the SymbolTable
    final Map <XmlName, Integer> aTrans = m_aTransitions.get (nState);
    final Integer aCached = aTrans.get (aName);
    if (aCached != null)
      return aCached.intValue ();

    final BitSet aCandidates;
    if (nState == START)
      aCandidates = m_aFirst;
    else
    {
      aCandidates = new BitSet ();
      final BitSet aCur = m_aStates.get (nState);
      for (int i = aCur.nextSetBit (0); i >= 0; i = aCur.nextSetBit (i + 1))
        aCandidates.or (m_aFollow[i]);
    }
    // Several candidate positions may carry the same name in a non-deterministic model: the next
    // state is the set of all of them
    final BitSet aNext = new BitSet ();
    for (int i = aCandidates.nextSetBit (0); i >= 0; i = aCandidates.nextSetBit (i + 1))
      if (m_aSymbols[i] == aName)
        aNext.set (i);
    final int nResult = aNext.isEmpty () ? ERROR : _getOrCreateState (aNext);
    aTrans.put (aName, Integer.valueOf (nResult));
    return nResult;
  }

  /**
   * @param nState
   *        The current state
   * @return <code>true</code> if the content may end in this state.
   */
  public boolean isFinal (final int nState)
  {
    return nState >= 0 && m_aFinal.get (nState).booleanValue ();
  }

  /**
   * @param nState
   *        The current state
   * @return The element names allowed next, for error messages.
   */
  @NonNull
  @ReturnsMutableCopy
  public List <String> getExpected (final int nState)
  {
    final List <String> ret = new ArrayList <> ();
    if (nState < 0)
      return ret;
    final BitSet aCandidates;
    if (nState == START)
      aCandidates = m_aFirst;
    else
    {
      aCandidates = new BitSet ();
      final BitSet aCur = m_aStates.get (nState);
      for (int i = aCur.nextSetBit (0); i >= 0; i = aCur.nextSetBit (i + 1))
        aCandidates.or (m_aFollow[i]);
    }
    // Several positions may carry the same name: report each name once
    for (int i = aCandidates.nextSetBit (0); i >= 0; i = aCandidates.nextSetBit (i + 1))
    {
      final String sName = m_aSymbols[i].getQName ();
      if (!ret.contains (sName))
        ret.add (sName);
    }
    return ret;
  }
}
