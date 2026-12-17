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
import org.jspecify.annotations.Nullable;

/**
 * The parsing APIs a {@link ParseTargets.ParseTarget} belongs to.
 *
 * @author Philip Helger
 */
public enum EParseApi
{
  /** SAX (and one pull parser doing the same work) */
  SAX ("sax", "SAX"),
  /** StAX cursor API */
  STAX ("stax", "StAX"),
  /** Tree build plus a full traversal: W3C DOMs and other tree models */
  DOM ("dom", "DOM / tree");

  private final String m_sID;
  private final String m_sDisplayName;

  EParseApi (@NonNull final String sID, @NonNull final String sDisplayName)
  {
    m_sID = sID;
    m_sDisplayName = sDisplayName;
  }

  @NonNull
  public String getID ()
  {
    return m_sID;
  }

  @NonNull
  public String getDisplayName ()
  {
    return m_sDisplayName;
  }

  @Nullable
  public static EParseApi getFromIDOrNull (@Nullable final String sID)
  {
    for (final EParseApi e : values ())
      if (e.m_sID.equals (sID))
        return e;
    return null;
  }
}
