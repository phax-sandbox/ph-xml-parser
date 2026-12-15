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
package com.helger.xmlparser.stax;

import javax.xml.stream.Location;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.Locator;
import org.xml.sax.SAXParseException;

import com.helger.annotation.concurrent.Immutable;

/**
 * An immutable StAX {@link Location}. The scanner counts no character offsets, so
 * {@link #getCharacterOffset()} is always -1.
 *
 * @author Philip Helger
 */
@Immutable
public final class StaxLocation implements Location
{
  /** The location of the end of the document: unknown, as with the JDK */
  public static final StaxLocation UNKNOWN = new StaxLocation (-1, -1, null, null);

  private final int m_nLine;
  private final int m_nColumn;
  private final String m_sPublicID;
  private final String m_sSystemID;

  /**
   * Constructor.
   *
   * @param nLine
   *        Line number, 1-based, -1 if unknown
   * @param nColumn
   *        Column number, 1-based, -1 if unknown
   * @param sPublicID
   *        Public ID. May be <code>null</code>.
   * @param sSystemID
   *        System ID. May be <code>null</code>.
   */
  public StaxLocation (final int nLine,
                       final int nColumn,
                       @Nullable final String sPublicID,
                       @Nullable final String sSystemID)
  {
    m_nLine = nLine;
    m_nColumn = nColumn;
    m_sPublicID = sPublicID;
    m_sSystemID = sSystemID;
  }

  public int getLineNumber ()
  {
    return m_nLine;
  }

  public int getColumnNumber ()
  {
    return m_nColumn;
  }

  public int getCharacterOffset ()
  {
    return -1;
  }

  @Nullable
  public String getPublicId ()
  {
    return m_sPublicID;
  }

  @Nullable
  public String getSystemId ()
  {
    return m_sSystemID;
  }

  @Override
  public String toString ()
  {
    return "[row,col,system-id]: [" + m_nLine + "," + m_nColumn + "," + m_sSystemID + "]";
  }

  /**
   * @param aLocator
   *        The locator to take the current position from. May not be <code>null</code>.
   * @return A snapshot of the locator's position
   */
  @NonNull
  public static StaxLocation of (@NonNull final Locator aLocator)
  {
    return new StaxLocation (aLocator.getLineNumber (),
                             aLocator.getColumnNumber (),
                             aLocator.getPublicId (),
                             aLocator.getSystemId ());
  }

  /**
   * @param ex
   *        The exception to take the position from. May not be <code>null</code>.
   * @return The position of the exception
   */
  @NonNull
  public static StaxLocation of (@NonNull final SAXParseException ex)
  {
    return new StaxLocation (ex.getLineNumber (), ex.getColumnNumber (), ex.getPublicId (), ex.getSystemId ());
  }
}
