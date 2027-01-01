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

import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.benchmark.ParseCounts;
import com.helger.xmlparser.benchmark.cli.BenchReport.TargetResult;

/**
 * Number formatting shared by the human readable writers (text and Markdown).
 *
 * @author Philip Helger
 */
@Immutable
final class ReportFormat
{
  static final String NONE = "-";

  private ReportFormat ()
  {}

  @NonNull
  private static String _fixed (final double d, final int nDecimals)
  {
    // formatting of doubles is the one case for String.format
    return String.format (Locale.ROOT, "%." + nDecimals + "f", Double.valueOf (d));
  }

  /**
   * @param aNs
   *        Nanoseconds. May be <code>null</code>.
   * @return E.g. "812 ns", "12.34 µs", "1.23 ms", "2.01 s"
   */
  @NonNull
  static String time (@Nullable final Double aNs)
  {
    if (aNs == null || aNs.isNaN ())
      return NONE;
    final double d = aNs.doubleValue ();
    if (d < 1_000)
      return _fixed (d, 0) + " ns";
    if (d < 1_000_000)
      return _fixed (d / 1_000, 2) + " µs";
    if (d < 1_000_000_000)
      return _fixed (d / 1_000_000, 2) + " ms";
    return _fixed (d / 1_000_000_000, 2) + " s";
  }

  /**
   * @param nBytes
   *        A size
   * @return E.g. "512 B", "4.20 KiB", "1.50 MiB"
   */
  @NonNull
  static String bytes (final double nBytes)
  {
    if (nBytes < 1024)
      return _fixed (nBytes, 0) + " B";
    if (nBytes < 1024 * 1024)
      return _fixed (nBytes / 1024, 2) + " KiB";
    if (nBytes < 1024 * 1024 * 1024)
      return _fixed (nBytes / (1024 * 1024), 2) + " MiB";
    return _fixed (nBytes / (1024 * 1024 * 1024), 2) + " GiB";
  }

  @NonNull
  static String bytes (@Nullable final Number aBytes)
  {
    return aBytes == null ? NONE : bytes (aBytes.doubleValue ());
  }

  @NonNull
  static String decimal (@Nullable final Double aValue)
  {
    return aValue == null ? NONE : _fixed (aValue.doubleValue (), 1);
  }

  @NonNull
  static String factor (@Nullable final Double aFactor)
  {
    return aFactor == null ? NONE : _fixed (aFactor.doubleValue (), 2) + "x";
  }

  @NonNull
  static String error (@NonNull final TargetResult aResult)
  {
    final Double aErrorNs = aResult.getErrorNs ();
    if (aErrorNs == null || aResult.getTimeNs () == null || aResult.getTimeNs ().doubleValue () <= 0)
      return NONE;
    return "±" + _fixed (aErrorNs.doubleValue () * 100 / aResult.getTimeNs ().doubleValue (), 1) + " %";
  }

  /**
   * @param aResult
   *        The result
   * @return "ok", "MISMATCH" or "-" if there are no counts
   */
  @NonNull
  static String countsCheck (@NonNull final TargetResult aResult)
  {
    final ParseCounts aCounts = aResult.getCounts ();
    if (aCounts == null)
      return NONE;
    return aResult.isCountsMismatch () ? "MISMATCH" : "ok";
  }

  /**
   * @param s
   *        A message
   * @return The first line, at most 200 characters
   */
  @NonNull
  static String shortMessage (@Nullable final String s)
  {
    if (s == null)
      return "";
    String ret = s.strip ();
    final int nEOL = ret.indexOf ('\n');
    if (nEOL >= 0)
      ret = ret.substring (0, nEOL).strip ();
    if (ret.length () > 200)
      ret = ret.substring (0, 197) + "...";
    return ret;
  }
}
