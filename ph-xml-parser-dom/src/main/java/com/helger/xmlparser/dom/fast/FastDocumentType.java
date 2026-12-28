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
package com.helger.xmlparser.dom.fast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.DocumentType;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * The document type of the fast DOM with its (read-only) entities and notations.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class FastDocumentType extends AbstractFastNode implements DocumentType
{
  private final String m_sName;
  private final String m_sPublicId;
  private final String m_sSystemId;
  private final String m_sInternalSubset;
  private final List <FastEntity> m_aEntities = new ArrayList <> ();
  private final List <FastNotation> m_aNotations = new ArrayList <> ();
  // user data while the document type has no owner document
  private Map <String, FastUserData> m_aOrphanUserData;

  /**
   * @param aDoc
   *        Owner document. May be <code>null</code> for a document type created by
   *        {@link FastDOMImplementation#createDocumentType(String, String, String)}.
   * @param sName
   *        Name of the document element
   * @param sPublicId
   *        Public ID. May be <code>null</code>.
   * @param sSystemId
   *        System ID. May be <code>null</code>.
   * @param sInternalSubset
   *        Internal subset. May be <code>null</code>.
   */
  public FastDocumentType (@Nullable final FastDocument aDoc,
                           @NonNull final String sName,
                           @Nullable final String sPublicId,
                           @Nullable final String sSystemId,
                           @Nullable final String sInternalSubset)
  {
    super (aDoc);
    m_sName = sName;
    m_sPublicId = sPublicId;
    m_sSystemId = sSystemId;
    m_sInternalSubset = sInternalSubset;
  }

  @Override
  @Nullable
  Map <String, FastUserData> getUserDataMap (final boolean bCreate)
  {
    final FastDocument aDoc = getOwnerFastDocument ();
    if (aDoc != null)
    {
      if (m_aOrphanUserData != null)
      {
        // the document type was added to a document: move the user data there
        final Map <String, FastUserData> aMap = aDoc.getUserDataMapOf (this, true);
        aMap.putAll (m_aOrphanUserData);
        m_aOrphanUserData = null;
      }
      return super.getUserDataMap (bCreate);
    }
    if (m_aOrphanUserData == null && bCreate)
      m_aOrphanUserData = new LinkedHashMap <> ();
    return m_aOrphanUserData;
  }

  /**
   * Internal: adds an entity. The entity is marked read-only.
   *
   * @param aEntity
   *        The entity to add. Must belong to the same document.
   */
  public final void internalAddEntity (@NonNull final FastEntity aEntity)
  {
    aEntity.internalSetReadOnly (true);
    m_aEntities.add (aEntity);
  }

  /**
   * Internal: adds a notation. The notation is marked read-only.
   *
   * @param aNotation
   *        The notation to add. Must belong to the same document.
   */
  public final void internalAddNotation (@NonNull final FastNotation aNotation)
  {
    // Notations have no children: the node itself is enough
    aNotation.internalSetReadOnly (false);
    m_aNotations.add (aNotation);
  }

  @Nullable
  final FastEntity getEntity (@NonNull final String sName)
  {
    for (final FastEntity aEntity : m_aEntities)
      if (aEntity.getNodeName ().equals (sName))
        return aEntity;
    return null;
  }

  @NonNull
  final List <FastEntity> getEntityList ()
  {
    return m_aEntities;
  }

  @NonNull
  final List <FastNotation> getNotationList ()
  {
    return m_aNotations;
  }

  public String getNodeName ()
  {
    return m_sName;
  }

  public short getNodeType ()
  {
    return Node.DOCUMENT_TYPE_NODE;
  }

  @Override
  public String getTextContent ()
  {
    return null;
  }

  public String getName ()
  {
    return m_sName;
  }

  public NamedNodeMap getEntities ()
  {
    return new FastReadOnlyNamedNodeMap (m_aEntities);
  }

  public NamedNodeMap getNotations ()
  {
    return new FastReadOnlyNamedNodeMap (m_aNotations);
  }

  public String getPublicId ()
  {
    return m_sPublicId;
  }

  public String getSystemId ()
  {
    return m_sSystemId;
  }

  public String getInternalSubset ()
  {
    return m_sInternalSubset;
  }
}
