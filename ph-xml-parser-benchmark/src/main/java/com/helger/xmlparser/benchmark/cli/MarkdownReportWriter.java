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

import java.io.IOException;
import java.io.Writer;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.benchmark.EParseApi;
import com.helger.xmlparser.benchmark.cli.BenchReport.FileResult;
import com.helger.xmlparser.benchmark.cli.ReportTables.Table;

/**
 * Writes the report as GitHub flavoured Markdown, ready for docs/benchmarks.
 *
 * @author Philip Helger
 */
@Immutable
public final class MarkdownReportWriter implements IReportWriter
{
  @NonNull
  private static String _cell (@NonNull final String s)
  {
    return s.replace ("|", "\\|").replace ('\n', ' ');
  }

  @NonNull
  private static String _code (@NonNull final String s)
  {
    return "`" + s.replace ("`", "'") + "`";
  }

  private static void _writeMap (@NonNull final StringBuilder aSB, @NonNull final String sTitle, @NonNull final Map <String, String> aMap)
  {
    aSB.append ("## ").append (sTitle).append ("\n\n");
    aSB.append ("| Key | Value |\n|---|---|\n");
    for (final Map.Entry <String, String> aEntry : aMap.entrySet ())
      aSB.append ("| ").append (_cell (aEntry.getKey ())).append (" | ").append (_cell (aEntry.getValue ())).append (" |\n");
    aSB.append ('\n');
  }

  private static void _writeTable (@NonNull final StringBuilder aSB, @NonNull final Table aTable)
  {
    aSB.append ('|');
    for (final String s : aTable.header ())
      aSB.append (' ').append (_cell (s)).append (" |");
    aSB.append ("\n|");
    for (final Boolean aNumeric : aTable.numeric ())
      aSB.append (aNumeric.booleanValue () ? "---:|" : "---|");
    aSB.append ('\n');
    for (final List <String> aRow : aTable.rows ())
    {
      aSB.append ('|');
      for (final String s : aRow)
        aSB.append (' ').append (_cell (s)).append (" |");
      aSB.append ('\n');
    }
    aSB.append ('\n');
  }

  public void write (@NonNull final BenchReport aReport, @NonNull final Writer aWriter) throws IOException
  {
    final StringBuilder aSB = new StringBuilder ();
    aSB.append ("# ph-xml-parser benchmark report\n\n");
    _writeMap (aSB, "Environment", aReport.getEnvironment ());
    _writeMap (aSB, "Settings", aReport.getSettings ());
    for (final FileResult aFile : aReport.getFiles ())
    {
      aSB.append ("## ").append (_code (aFile.getPath ())).append ("\n\n");
      aSB.append (ReportTables.getFileDescription (aFile)).append ("\n\n");
      for (final EParseApi eApi : EParseApi.values ())
      {
        final Table aTable = ReportTables.createTable (aReport, aFile, eApi);
        if (!aTable.rows ().isEmpty ())
        {
          aSB.append ("### ").append (eApi.getDisplayName ()).append ("\n\n");
          _writeTable (aSB, aTable);
        }
      }
      final List <String> aProblems = ReportTables.getProblems (aFile);
      if (!aProblems.isEmpty ())
      {
        aSB.append ("### Problems\n\n");
        for (final String sProblem : aProblems)
          aSB.append ("- ").append (sProblem.replace ("\n", " ")).append ('\n');
        aSB.append ('\n');
      }
    }
    aWriter.write (aSB.toString ());
  }
}
