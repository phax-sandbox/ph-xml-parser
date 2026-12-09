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
package com.helger.xmlparser.dom.compact;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.DocumentType;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * The document type node of the compact DOM.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class CompactDocumentType extends AbstractCompactNode implements DocumentType
{
  private final String m_sName;
  private final String m_sPublicID;
  private final String m_sSystemID;
  private final String m_sInternalSubset;
  private final List <Node> m_aEntities = new ArrayList <> ();
  private final List <Node> m_aNotations = new ArrayList <> ();

  CompactDocumentType (@NonNull final CompactDocument aDoc,
                       final int nIndex,
                       @NonNull final String sName,
                       @Nullable final String sPublicID,
                       @Nullable final String sSystemID,
                       @Nullable final String sInternalSubset)
  {
    super (aDoc, nIndex);
    m_sName = sName;
    m_sPublicID = sPublicID;
    m_sSystemID = sSystemID;
    m_sInternalSubset = sInternalSubset;
  }

  void addEntity (@NonNull final Node aEntity)
  {
    m_aEntities.add (aEntity);
  }

  void addNotation (@NonNull final Node aNotation)
  {
    m_aNotations.add (aNotation);
  }

  public String getNodeName ()
  {
    return m_sName;
  }

  public short getNodeType ()
  {
    return DOCUMENT_TYPE_NODE;
  }

  @Override
  public String getTextContent ()
  {
    return null;
  }

  @Override
  public boolean hasChildNodes ()
  {
    return false;
  }

  public String getName ()
  {
    return m_sName;
  }

  public NamedNodeMap getEntities ()
  {
    return new CompactNodeListMap (m_aEntities);
  }

  public NamedNodeMap getNotations ()
  {
    return new CompactNodeListMap (m_aNotations);
  }

  public String getPublicId ()
  {
    return m_sPublicID;
  }

  public String getSystemId ()
  {
    return m_sSystemID;
  }

  public String getInternalSubset ()
  {
    return m_sInternalSubset;
  }
}
