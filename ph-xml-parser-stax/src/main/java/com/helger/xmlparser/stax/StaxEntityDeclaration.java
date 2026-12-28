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
import javax.xml.stream.events.EntityDeclaration;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.WillNotClose;
import com.helger.annotation.concurrent.Immutable;

/**
 * An entity declaration of the DTD. As with the JDK, the system ID is the one written in the
 * declaration and the base URI the one of the entity that contains the declaration; the name of a
 * parameter entity starts with '%'.
 *
 * @author Philip Helger
 */
@Immutable
public final class StaxEntityDeclaration extends AbstractStaxEvent implements EntityDeclaration
{
  private final String m_sName;
  private final String m_sReplacementText;
  private final String m_sPublicID;
  private final String m_sSystemID;
  private final String m_sNotationName;
  private final String m_sBaseURI;

  /**
   * Constructor.
   *
   * @param sName
   *        Entity name, with a leading '%' for a parameter entity. May not be <code>null</code>.
   * @param sReplacementText
   *        The replacement text of an internal entity, <code>null</code> for an external one
   * @param sPublicID
   *        Public ID of an external entity. May be <code>null</code>.
   * @param sSystemID
   *        System ID of an external entity as written. May be <code>null</code>.
   * @param sNotationName
   *        Notation name of an unparsed entity. May be <code>null</code>.
   * @param sBaseURI
   *        Base URI of an external entity. May be <code>null</code>.
   */
  public StaxEntityDeclaration (@NonNull final String sName,
                                @Nullable final String sReplacementText,
                                @Nullable final String sPublicID,
                                @Nullable final String sSystemID,
                                @Nullable final String sNotationName,
                                @Nullable final String sBaseURI)
  {
    super (null);
    m_sName = sName;
    m_sReplacementText = sReplacementText;
    m_sPublicID = sPublicID;
    m_sSystemID = sSystemID;
    m_sNotationName = sNotationName;
    m_sBaseURI = sBaseURI;
  }

  public int getEventType ()
  {
    return XMLStreamConstants.ENTITY_DECLARATION;
  }

  @NonNull
  public String getName ()
  {
    return m_sName;
  }

  @Nullable
  public String getReplacementText ()
  {
    return m_sReplacementText;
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

  @Nullable
  public String getNotationName ()
  {
    return m_sNotationName;
  }

  @Nullable
  public String getBaseURI ()
  {
    return m_sBaseURI;
  }

  @Override
  protected void writeTo (@NonNull @WillNotClose final Writer aWriter) throws IOException
  {
    aWriter.write ("<!ENTITY ");
    if (m_sName.startsWith ("%"))
      aWriter.write ("% " + m_sName.substring (1));
    else
      aWriter.write (m_sName);
    if (m_sReplacementText != null)
    {
      aWriter.write (" \"");
      writeEscaped (aWriter, m_sReplacementText);
      aWriter.write ('"');
    }
    else
    {
      if (m_sPublicID != null)
        aWriter.write (" PUBLIC \"" + m_sPublicID + "\" \"" + m_sSystemID + "\"");
      else
        aWriter.write (" SYSTEM \"" + m_sSystemID + "\"");
      if (m_sNotationName != null)
        aWriter.write (" NDATA " + m_sNotationName);
    }
    aWriter.write ('>');
  }
}
