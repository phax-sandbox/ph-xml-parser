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

import java.io.IOException;
import java.io.Writer;

import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.events.NotationDeclaration;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.WillNotClose;
import com.helger.annotation.concurrent.Immutable;

/**
 * A notation declaration of the DTD. The system ID is the one written in the declaration.
 *
 * @author Philip Helger
 */
@Immutable
public final class StaxNotationDeclaration extends AbstractStaxEvent implements NotationDeclaration
{
  private final String m_sName;
  private final String m_sPublicID;
  private final String m_sSystemID;

  /**
   * Constructor.
   *
   * @param sName
   *        Notation name. May not be <code>null</code>.
   * @param sPublicID
   *        Public ID. May be <code>null</code>.
   * @param sSystemID
   *        System ID as written. May be <code>null</code>.
   */
  public StaxNotationDeclaration (@NonNull final String sName,
                                  @Nullable final String sPublicID,
                                  @Nullable final String sSystemID)
  {
    super (null);
    m_sName = sName;
    m_sPublicID = sPublicID;
    m_sSystemID = sSystemID;
  }

  public int getEventType ()
  {
    return XMLStreamConstants.NOTATION_DECLARATION;
  }

  @NonNull
  public String getName ()
  {
    return m_sName;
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
  protected void writeTo (@NonNull @WillNotClose final Writer aWriter) throws IOException
  {
    aWriter.write ("<!NOTATION " + m_sName);
    if (m_sPublicID != null)
    {
      // a public ID (PubidChar) never contains a double quote
      aWriter.write (" PUBLIC \"" + m_sPublicID + "\"");
      if (m_sSystemID != null)
      {
        aWriter.write (' ');
        writeSystemLiteral (aWriter, m_sSystemID);
      }
    }
    else
    {
      aWriter.write (" SYSTEM ");
      writeSystemLiteral (aWriter, m_sSystemID);
    }
    aWriter.write ('>');
  }
}
