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
package com.helger.xmlparser.benchmark;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * Mutable counters filled by the workloads of {@link Workloads}: the number of elements, the number
 * of attributes (without namespace declarations) and the number of text characters (text, CDATA and
 * white space, without comments). They are compared between the implementations of one API to find
 * parsers that see a different document.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class ParseCounts
{
  long m_nElements;
  long m_nAttributes;
  long m_nTextChars;

  public ParseCounts ()
  {}

  public ParseCounts (final long nElements, final long nAttributes, final long nTextChars)
  {
    m_nElements = nElements;
    m_nAttributes = nAttributes;
    m_nTextChars = nTextChars;
  }

  public void reset ()
  {
    m_nElements = 0;
    m_nAttributes = 0;
    m_nTextChars = 0;
  }

  public long getElements ()
  {
    return m_nElements;
  }

  public long getAttributes ()
  {
    return m_nAttributes;
  }

  public long getTextChars ()
  {
    return m_nTextChars;
  }

  public boolean isSameCounts (@NonNull final ParseCounts aOther)
  {
    return m_nElements == aOther.m_nElements && m_nAttributes == aOther.m_nAttributes && m_nTextChars == aOther.m_nTextChars;
  }

  @NonNull
  public ParseCounts getClone ()
  {
    return new ParseCounts (m_nElements, m_nAttributes, m_nTextChars);
  }

  @Override
  public String toString ()
  {
    return m_nElements + " elements, " + m_nAttributes + " attributes, " + m_nTextChars + " text characters";
  }
}
