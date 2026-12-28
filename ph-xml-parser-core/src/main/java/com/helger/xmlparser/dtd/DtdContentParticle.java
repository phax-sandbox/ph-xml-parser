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
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.ReturnsMutableObject;
import com.helger.xmlparser.parser.XmlName;

/**
 * A content particle of an element content model: a name, a sequence or a choice, each with an
 * occurrence indicator.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class DtdContentParticle
{
  /** Kind: element name */
  public static final int KIND_NAME = 0;
  /** Kind: sequence (comma separated) */
  public static final int KIND_SEQ = 1;
  /** Kind: choice (bar separated) */
  public static final int KIND_CHOICE = 2;

  private final int m_nKind;
  private final XmlName m_aName;
  private final List <DtdContentParticle> m_aChildren;
  private char m_cOccurrence;

  /**
   * @param nKind
   *        One of the KIND_ constants
   * @param aName
   *        The element name for {@link #KIND_NAME}, <code>null</code> otherwise
   */
  public DtdContentParticle (final int nKind, @Nullable final XmlName aName)
  {
    m_nKind = nKind;
    m_aName = aName;
    m_aChildren = nKind == KIND_NAME ? null : new ArrayList <> ();
  }

  /**
   * @return The kind
   */
  public int getKind ()
  {
    return m_nKind;
  }

  /**
   * @return The element name of a name particle
   */
  @Nullable
  public XmlName getName ()
  {
    return m_aName;
  }

  /**
   * @return The children of a sequence or choice. <code>null</code> for a name.
   */
  @Nullable
  @ReturnsMutableObject
  public List <DtdContentParticle> getChildren ()
  {
    return m_aChildren;
  }

  /**
   * @param aChild
   *        The child to add
   */
  public void addChild (@NonNull final DtdContentParticle aChild)
  {
    m_aChildren.add (aChild);
  }

  /**
   * @return The occurrence indicator ('?', '*', '+') or 0 for exactly once.
   */
  public char getOccurrence ()
  {
    return m_cOccurrence;
  }

  /**
   * @param c
   *        The occurrence indicator ('?', '*', '+') or 0 for exactly once.
   */
  public void setOccurrence (final char c)
  {
    m_cOccurrence = c;
  }

  /**
   * Appends the model in the compact form SAX DeclHandler uses, e.g. <code>(a,(b|c)*)</code>.
   *
   * @param aSB
   *        The target
   */
  public void appendTo (@NonNull final StringBuilder aSB)
  {
    if (m_nKind == KIND_NAME)
      aSB.append (m_aName.getQName ());
    else
    {
      aSB.append ('(');
      final char cSep = m_nKind == KIND_SEQ ? ',' : '|';
      for (int i = 0; i < m_aChildren.size (); i++)
      {
        if (i > 0)
          aSB.append (cSep);
        m_aChildren.get (i).appendTo (aSB);
      }
      aSB.append (')');
    }
    if (m_cOccurrence != 0)
      aSB.append (m_cOccurrence);
  }

  @Override
  public String toString ()
  {
    final StringBuilder aSB = new StringBuilder ();
    appendTo (aSB);
    return aSB.toString ();
  }
}
