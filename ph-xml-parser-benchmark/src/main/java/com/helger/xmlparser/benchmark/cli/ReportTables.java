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

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.benchmark.EParseApi;
import com.helger.xmlparser.benchmark.ParseCounts;
import com.helger.xmlparser.benchmark.cli.BenchReport.FileResult;
import com.helger.xmlparser.benchmark.cli.BenchReport.TargetResult;

/**
 * The result tables shared by the human readable writers (text and Markdown): one table per file
 * and API, and the list of problems (errors and count mismatches).
 *
 * @author Philip Helger
 */
@Immutable
final class ReportTables
{
  /**
   * A table: the header, the rows and which columns are numbers (right aligned).
   *
   * @param header
   *        Column titles
   * @param numeric
   *        Per column: right aligned
   * @param rows
   *        The cells
   */
  @NotThreadSafe
  record Table (@NonNull List <String> header, @NonNull List <Boolean> numeric, @NonNull List <List <String>> rows)
  {}

  private ReportTables ()
  {}

  /**
   * @param aReport
   *        The report (for the optional columns)
   * @param aFile
   *        The file
   * @param eApi
   *        The API
   * @return The table, <code>null</code>-free; without rows if the API was not part of the run
   */
  @NonNull
  static Table createTable (@NonNull final BenchReport aReport, @NonNull final FileResult aFile, @NonNull final EParseApi eApi)
  {
    final boolean bAlloc = aReport.hasAllocBytes ();
    final boolean bRetained = aReport.hasRetainedBytes () && eApi == EParseApi.DOM;
    final List <String> aHeader = new ArrayList <> (List.of ("Implementation",
                                                             "Version",
                                                             "Time/parse",
                                                             "Error",
                                                             "MiB/s",
                                                             "vs fastest",
                                                             "vs JDK"));
    final List <Boolean> aNumeric = new ArrayList <> (List.of (Boolean.FALSE,
                                                               Boolean.FALSE,
                                                               Boolean.TRUE,
                                                               Boolean.TRUE,
                                                               Boolean.TRUE,
                                                               Boolean.TRUE,
                                                               Boolean.TRUE));
    if (bAlloc)
    {
      aHeader.add ("Alloc/parse");
      aNumeric.add (Boolean.TRUE);
    }
    if (bRetained)
    {
      aHeader.add ("Retained heap");
      aNumeric.add (Boolean.TRUE);
    }
    aHeader.add ("Counts");
    aNumeric.add (Boolean.FALSE);

    final Double aFastestNs = aFile.getFastestTimeNs (eApi);
    final Double aJdkNs = aFile.getJdkTimeNs (eApi);
    final List <List <String>> aRows = new ArrayList <> ();
    for (final TargetResult aResult : aFile.getResults ())
      if (aResult.getTarget ().api () == eApi)
      {
        final List <String> aRow = new ArrayList <> ();
        aRow.add (aResult.getTarget ().impl ());
        aRow.add (aResult.getVersion ());
        if (aResult.isOK ())
        {
          aRow.add (ReportFormat.time (aResult.getTimeNs ()));
          aRow.add (ReportFormat.error (aResult));
          aRow.add (ReportFormat.decimal (aFile.getMiBPerSecond (aResult)));
          aRow.add (ReportFormat.factor (FileResult.getFactor (aResult, aFastestNs)));
          aRow.add (ReportFormat.factor (FileResult.getFactor (aResult, aJdkNs)));
        }
        else
        {
          aRow.add (aResult.getStatus ().getID ());
          for (int i = 0; i < 4; i++)
            aRow.add (ReportFormat.NONE);
        }
        if (bAlloc)
          aRow.add (ReportFormat.bytes (aResult.getAllocBytes ()));
        if (bRetained)
          aRow.add (ReportFormat.bytes (aResult.getRetainedBytes ()));
        aRow.add (ReportFormat.countsCheck (aResult));
        aRows.add (aRow);
      }
    return new Table (aHeader, aNumeric, aRows);
  }

  /**
   * @param aFile
   *        The file
   * @return One line per error and per count mismatch
   */
  @NonNull
  static List <String> getProblems (@NonNull final FileResult aFile)
  {
    final List <String> ret = new ArrayList <> ();
    for (final TargetResult aResult : aFile.getResults ())
    {
      final String sID = aResult.getTarget ().getID ();
      switch (aResult.getStatus ())
      {
        case ERROR -> ret.add (sID + ": error: " + ReportFormat.shortMessage (aResult.getMessage ()));
        case NOT_AVAILABLE -> ret.add (sID + ": not available: " + ReportFormat.shortMessage (aResult.getMessage ()));
        default ->
        {
          // measured
        }
      }
      if (aResult.isCountsMismatch ())
      {
        final TargetResult aReference = aFile.getResultOfTarget (aResult.getCountsMismatchReferenceID ());
        final ParseCounts aRefCounts = aReference == null ? null : aReference.getCounts ();
        ret.add (sID +
                 ": counts differ from " +
                 aResult.getCountsMismatchReferenceID () +
                 ": " +
                 aResult.getCounts () +
                 " instead of " +
                 aRefCounts);
      }
    }
    return ret;
  }

  /**
   * @param aFile
   *        The file
   * @return E.g. "1.23 MiB, UTF-8, DOCTYPE"
   */
  @NonNull
  static String getFileDescription (@NonNull final FileResult aFile)
  {
    final StringBuilder aSB = new StringBuilder ();
    aSB.append (ReportFormat.bytes (aFile.getSize ()));
    aSB.append (", encoding ").append (aFile.getEncoding () == null ? "unknown" : aFile.getEncoding ());
    if (aFile.getHasDoctype () != null)
      aSB.append (aFile.getHasDoctype ().booleanValue () ? ", with DOCTYPE" : ", no DOCTYPE");
    return aSB.toString ();
  }
}
