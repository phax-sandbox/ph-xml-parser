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
package com.helger.xmlparser.benchmark.cli;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Measurement presets of the command line tool. Each value can be overridden by its own option.
 *
 * @author Philip Helger
 */
public enum EPreset
{
  /**
   * A first impression in minutes. Five measurement iterations: with three, the 99.9 % confidence
   * interval of JMH (t = 31.6) makes the error useless.
   */
  QUICK ("quick", 1, 2, 5, 1),
  /** The settings of the JMH benchmarks of this module (and of the reports in docs/benchmarks) */
  DEFAULT ("default", 1, 4, 5, 2),
  /** Two forks for more stable numbers */
  THOROUGH ("thorough", 2, 4, 5, 2);

  private final String m_sID;
  private final int m_nForks;
  private final int m_nWarmupIterations;
  private final int m_nIterations;
  private final int m_nSecondsPerIteration;

  EPreset (@NonNull final String sID,
           final int nForks,
           final int nWarmupIterations,
           final int nIterations,
           final int nSecondsPerIteration)
  {
    m_sID = sID;
    m_nForks = nForks;
    m_nWarmupIterations = nWarmupIterations;
    m_nIterations = nIterations;
    m_nSecondsPerIteration = nSecondsPerIteration;
  }

  @NonNull
  public String getID ()
  {
    return m_sID;
  }

  public int getForks ()
  {
    return m_nForks;
  }

  public int getWarmupIterations ()
  {
    return m_nWarmupIterations;
  }

  public int getIterations ()
  {
    return m_nIterations;
  }

  public int getSecondsPerIteration ()
  {
    return m_nSecondsPerIteration;
  }

  @Nullable
  public static EPreset getFromIDOrNull (@Nullable final String sID)
  {
    for (final EPreset e : values ())
      if (e.m_sID.equals (sID))
        return e;
    return null;
  }
}
