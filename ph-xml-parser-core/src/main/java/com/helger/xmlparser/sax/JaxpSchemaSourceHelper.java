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
package com.helger.xmlparser.sax;

import java.io.File;
import java.io.InputStream;

import javax.xml.transform.Source;
import javax.xml.transform.stream.StreamSource;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.InputSource;
import org.xml.sax.SAXNotSupportedException;

import com.helger.annotation.concurrent.Immutable;

/**
 * Converts the value of the JAXP 1.2 schemaSource property (String URI, InputStream, File,
 * InputSource or an array of those) into transformation sources.
 *
 * @author Philip Helger
 */
@Immutable
public final class JaxpSchemaSourceHelper
{
  private JaxpSchemaSourceHelper ()
  {}

  @NonNull
  private static Source _getSource (@Nullable final Object aValue) throws SAXNotSupportedException
  {
    if (aValue instanceof final String sURI)
      return new StreamSource (sURI);
    if (aValue instanceof final InputStream aIS)
      return new StreamSource (aIS);
    if (aValue instanceof final File aFile)
      return new StreamSource (aFile);
    if (aValue instanceof final InputSource aIS)
    {
      // the system ID is kept as well: it is the base for relative includes and imports
      final StreamSource ret = new StreamSource (aIS.getSystemId ());
      if (aIS.getByteStream () != null)
        ret.setInputStream (aIS.getByteStream ());
      else
        if (aIS.getCharacterStream () != null)
          ret.setReader (aIS.getCharacterStream ());
      return ret;
    }
    throw new SAXNotSupportedException ("Unsupported schema source type " + (aValue == null ? "null" : aValue.getClass ().getName ()));
  }

  /**
   * @param aValue
   *        The property value
   * @return The sources
   * @throws SAXNotSupportedException
   *         for an unsupported value type
   */
  @NonNull
  public static Source @NonNull [] getSources (@NonNull final Object aValue) throws SAXNotSupportedException
  {
    if (aValue instanceof final Object [] aArray)
    {
      final Source [] ret = new Source [aArray.length];
      for (int i = 0; i < aArray.length; i++)
        ret[i] = _getSource (aArray[i]);
      return ret;
    }
    return new Source [] { _getSource (aValue) };
  }
}
