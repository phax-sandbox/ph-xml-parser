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
 * Writes the report as aligned console tables (the default format).
 *
 * @author Philip Helger
 */
@Immutable
public final class TextReportWriter implements IReportWriter
{
  private static final String INDENT = "  ";

  private static void _pad (@NonNull final StringBuilder aSB, @NonNull final String s, final int nWidth, final boolean bRight)
  {
    final int nPad = nWidth - s.length ();
    if (bRight)
      aSB.append (" ".repeat (Math.max (0, nPad))).append (s);
    else
      aSB.append (s).append (" ".repeat (Math.max (0, nPad)));
  }

  private static void _writeMap (@NonNull final StringBuilder aSB, @NonNull final String sTitle, @NonNull final Map <String, String> aMap)
  {
    aSB.append (sTitle).append ('\n');
    int nWidth = 0;
    for (final String sKey : aMap.keySet ())
      nWidth = Math.max (nWidth, sKey.length ());
    for (final Map.Entry <String, String> aEntry : aMap.entrySet ())
    {
      aSB.append (INDENT);
      _pad (aSB, aEntry.getKey (), nWidth, false);
      aSB.append ("  ").append (aEntry.getValue ()).append ('\n');
    }
    aSB.append ('\n');
  }

  private static void _writeTable (@NonNull final StringBuilder aSB, @NonNull final Table aTable)
  {
    final int nCols = aTable.header ().size ();
    final int [] aWidths = new int [nCols];
    for (int i = 0; i < nCols; i++)
      aWidths[i] = aTable.header ().get (i).length ();
    for (final List <String> aRow : aTable.rows ())
      for (int i = 0; i < nCols; i++)
        aWidths[i] = Math.max (aWidths[i], aRow.get (i).length ());
    final StringBuilder aLine = new StringBuilder ();
    for (int i = 0; i < nCols; i++)
    {
      if (i > 0)
        aLine.append ("  ");
      _pad (aLine, aTable.header ().get (i), aWidths[i], aTable.numeric ().get (i).booleanValue ());
    }
    aSB.append (INDENT).append (aLine.toString ().stripTrailing ()).append ('\n');
    int nTotal = 2 * (nCols - 1);
    for (final int n : aWidths)
      nTotal += n;
    aSB.append (INDENT).append ("-".repeat (nTotal)).append ('\n');
    for (final List <String> aRow : aTable.rows ())
    {
      aLine.setLength (0);
      for (int i = 0; i < nCols; i++)
      {
        if (i > 0)
          aLine.append ("  ");
        _pad (aLine, aRow.get (i), aWidths[i], aTable.numeric ().get (i).booleanValue ());
      }
      aSB.append (INDENT).append (aLine.toString ().stripTrailing ()).append ('\n');
    }
  }

  public void write (@NonNull final BenchReport aReport, @NonNull final Writer aWriter) throws IOException
  {
    final StringBuilder aSB = new StringBuilder ();
    aSB.append ("ph-xml-parser benchmark report\n\n");
    _writeMap (aSB, "Environment", aReport.getEnvironment ());
    _writeMap (aSB, "Settings", aReport.getSettings ());
    for (final FileResult aFile : aReport.getFiles ())
    {
      aSB.append ("File ").append (aFile.getPath ()).append (" (").append (ReportTables.getFileDescription (aFile)).append (")\n");
      for (final EParseApi eApi : EParseApi.values ())
      {
        final Table aTable = ReportTables.createTable (aReport, aFile, eApi);
        if (!aTable.rows ().isEmpty ())
        {
          aSB.append ('\n').append (INDENT).append (eApi.getDisplayName ()).append ('\n');
          _writeTable (aSB, aTable);
        }
      }
      final List <String> aProblems = ReportTables.getProblems (aFile);
      if (!aProblems.isEmpty ())
      {
        aSB.append ('\n').append (INDENT).append ("Problems\n");
        for (final String sProblem : aProblems)
          aSB.append (INDENT).append ("- ").append (sProblem).append ('\n');
      }
      aSB.append ('\n');
    }
    aWriter.write (aSB.toString ());
  }
}
