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
 * The report formats of the command line tool.
 *
 * @author Philip Helger
 */
public enum EOutputFormat
{
  /** Aligned console tables */
  TEXT ("text", "txt"),
  /** GitHub flavoured Markdown tables */
  MARKDOWN ("md", "md"),
  /** JSON */
  JSON ("json", "json"),
  /** XML, see the schema ph-xml-parser-bench-report.xsd */
  XML ("xml", "xml");

  private final String m_sID;
  private final String m_sFileExtension;

  EOutputFormat (@NonNull final String sID, @NonNull final String sFileExtension)
  {
    m_sID = sID;
    m_sFileExtension = sFileExtension;
  }

  @NonNull
  public String getID ()
  {
    return m_sID;
  }

  @NonNull
  public String getFileExtension ()
  {
    return m_sFileExtension;
  }

  @NonNull
  public IReportWriter createWriter ()
  {
    return switch (this)
    {
      case TEXT -> new TextReportWriter ();
      case MARKDOWN -> new MarkdownReportWriter ();
      case JSON -> new JsonReportWriter ();
      case XML -> new XmlReportWriter ();
    };
  }

  @Nullable
  public static EOutputFormat getFromIDOrNull (@Nullable final String sID)
  {
    for (final EOutputFormat e : values ())
      if (e.m_sID.equals (sID))
        return e;
    return null;
  }
}
