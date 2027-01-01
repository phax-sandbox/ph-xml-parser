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
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.benchmark.ParseCounts;
import com.helger.xmlparser.benchmark.cli.BenchReport.FileResult;
import com.helger.xmlparser.benchmark.cli.BenchReport.TargetResult;

/**
 * Writes the report as JSON with plain JDK means (no JSON library). Missing values are
 * <code>null</code>, so that every object has the same keys. Times are in nanoseconds per parse,
 * sizes in bytes.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class JsonReportWriter implements IReportWriter
{
  private final StringBuilder m_aSB = new StringBuilder ();
  private int m_nIndent;
  private boolean m_bFirst = true;

  private static void _appendString (@NonNull final StringBuilder aSB, @Nullable final String s)
  {
    if (s == null)
    {
      aSB.append ("null");
      return;
    }
    aSB.append ('"');
    for (int i = 0; i < s.length (); i++)
    {
      final char c = s.charAt (i);
      switch (c)
      {
        case '"' -> aSB.append ("\\\"");
        case '\\' -> aSB.append ("\\\\");
        case '\n' -> aSB.append ("\\n");
        case '\r' -> aSB.append ("\\r");
        case '\t' -> aSB.append ("\\t");
        default ->
        {
          if (c < 0x20)
          {
            final String sHex = Integer.toHexString (c);
            aSB.append ("\\u").append ("0".repeat (4 - sHex.length ())).append (sHex);
          }
          else
            aSB.append (c);
        }
      }
    }
    aSB.append ('"');
  }

  private void _newLine ()
  {
    m_aSB.append ('\n').append ("  ".repeat (m_nIndent));
  }

  private void _key (@NonNull final String sKey)
  {
    if (!m_bFirst)
      m_aSB.append (',');
    m_bFirst = false;
    _newLine ();
    _appendString (m_aSB, sKey);
    m_aSB.append (": ");
  }

  private void _open (final char c)
  {
    m_aSB.append (c);
    m_nIndent++;
    m_bFirst = true;
  }

  private void _close (final char c)
  {
    m_nIndent--;
    if (!m_bFirst)
      _newLine ();
    m_aSB.append (c);
    m_bFirst = false;
  }

  private void _arrayElement ()
  {
    if (!m_bFirst)
      m_aSB.append (',');
    m_bFirst = false;
    _newLine ();
  }

  private void _string (@NonNull final String sKey, @Nullable final String sValue)
  {
    _key (sKey);
    _appendString (m_aSB, sValue);
  }

  private void _number (@NonNull final String sKey, @Nullable final Number aValue)
  {
    _key (sKey);
    if (aValue == null || (aValue instanceof final Double aDouble && (aDouble.isNaN () || aDouble.isInfinite ())))
      m_aSB.append ("null");
    else
      m_aSB.append (aValue.toString ());
  }

  private void _boolean (@NonNull final String sKey, @Nullable final Boolean aValue)
  {
    _key (sKey);
    m_aSB.append (aValue == null ? "null" : aValue.toString ());
  }

  private void _map (@NonNull final String sKey, @NonNull final Map <String, String> aMap)
  {
    _key (sKey);
    _open ('{');
    for (final Map.Entry <String, String> aEntry : aMap.entrySet ())
      _string (aEntry.getKey (), aEntry.getValue ());
    _close ('}');
  }

  private void _result (@NonNull final FileResult aFile, @NonNull final TargetResult aResult)
  {
    _arrayElement ();
    _open ('{');
    _string ("target", aResult.getTarget ().getID ());
    _string ("api", aResult.getTarget ().api ().getID ());
    _string ("implementation", aResult.getTarget ().impl ());
    _string ("version", aResult.getVersion ());
    _string ("status", aResult.getStatus ().getID ());
    _string ("message", aResult.getMessage ());
    _number ("timeNs", aResult.getTimeNs ());
    _number ("errorNs", aResult.getErrorNs ());
    _number ("mibPerSecond", aFile.getMiBPerSecond (aResult));
    _number ("factorToFastest", FileResult.getFactor (aResult, aFile.getFastestTimeNs (aResult.getTarget ().api ())));
    _number ("factorToJdk", FileResult.getFactor (aResult, aFile.getJdkTimeNs (aResult.getTarget ().api ())));
    _number ("allocBytesPerParse", aResult.getAllocBytes ());
    _number ("retainedBytes", aResult.getRetainedBytes ());
    final ParseCounts aCounts = aResult.getCounts ();
    _key ("counts");
    if (aCounts == null)
      m_aSB.append ("null");
    else
    {
      _open ('{');
      _number ("elements", Long.valueOf (aCounts.getElements ()));
      _number ("attributes", Long.valueOf (aCounts.getAttributes ()));
      _number ("textChars", Long.valueOf (aCounts.getTextChars ()));
      _close ('}');
    }
    _string ("countsMismatchWith", aResult.getCountsMismatchReferenceID ());
    _close ('}');
  }

  public void write (@NonNull final BenchReport aReport, @NonNull final Writer aWriter) throws IOException
  {
    m_aSB.setLength (0);
    m_nIndent = 0;
    m_bFirst = true;
    _open ('{');
    _map ("environment", aReport.getEnvironment ());
    _map ("settings", aReport.getSettings ());
    _key ("files");
    _open ('[');
    for (final FileResult aFile : aReport.getFiles ())
    {
      _arrayElement ();
      _open ('{');
      _string ("path", aFile.getPath ());
      _number ("size", Long.valueOf (aFile.getSize ()));
      _string ("encoding", aFile.getEncoding ());
      _boolean ("hasDoctype", aFile.getHasDoctype ());
      _key ("results");
      _open ('[');
      for (final TargetResult aResult : aFile.getResults ())
        _result (aFile, aResult);
      _close (']');
      _close ('}');
    }
    _close (']');
    _close ('}');
    m_aSB.append ('\n');
    aWriter.write (m_aSB.toString ());
  }
}
