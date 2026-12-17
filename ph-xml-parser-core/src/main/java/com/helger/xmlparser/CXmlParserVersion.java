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
package com.helger.xmlparser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import com.helger.annotation.concurrent.Immutable;

/**
 * Contains the version of the ph-xml-parser library. Plain JDK (no logging library), because the
 * core has no runtime dependencies.
 *
 * @author Philip Helger
 */
@Immutable
public final class CXmlParserVersion
{
  private static final String PROPERTIES_FILE = "ph-xml-parser-version.properties";
  private static final String UNDEFINED = "undefined";

  /** Current version - from properties file */
  public static final String BUILD_VERSION;
  /** Build timestamp - from properties file */
  public static final String BUILD_TIMESTAMP;

  static
  {
    String sVersion = null;
    String sTimestamp = null;
    try (final InputStream aIS = CXmlParserVersion.class.getClassLoader ().getResourceAsStream (PROPERTIES_FILE))
    {
      if (aIS != null)
      {
        final Properties aProps = new Properties ();
        aProps.load (new InputStreamReader (aIS, StandardCharsets.UTF_8));
        sVersion = aProps.getProperty ("version");
        sTimestamp = aProps.getProperty ("timestamp");
      }
    }
    catch (final IOException ex)
    {
      // Handled below
    }
    if (sVersion == null || sTimestamp == null)
      System.getLogger (CXmlParserVersion.class.getName ())
            .log (System.Logger.Level.ERROR,
                  "Failed to read the version from '" +
                                             PROPERTIES_FILE +
                                             "'. If that happens during development, please rebuild the project.");
    BUILD_VERSION = sVersion != null ? sVersion : UNDEFINED;
    BUILD_TIMESTAMP = sTimestamp != null ? sTimestamp : UNDEFINED;
  }

  private CXmlParserVersion ()
  {}
}
