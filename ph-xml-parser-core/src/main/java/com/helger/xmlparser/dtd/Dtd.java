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
package com.helger.xmlparser.dtd;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.annotation.style.ReturnsMutableObject;
import com.helger.xmlparser.parser.XmlName;

/**
 * The document type declaration of one document: name, external ID, internal subset text and all
 * declarations from both subsets. Declarations keep the order in which they were made.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class Dtd
{
  private final XmlName m_aName;
  private String m_sPublicID;
  private String m_sSystemID;
  private String m_sInternalSubset;
  private String m_sDoctypeText;
  private final Map <XmlName, DtdElementDecl> m_aElements = new LinkedHashMap <> ();
  private final Map <String, DtdEntityDecl> m_aGeneralEntities = new LinkedHashMap <> ();
  // No declaration order needed: parameter entities are never listed
  private final Map <String, DtdEntityDecl> m_aParameterEntities = new HashMap <> ();
  private final Map <String, DtdNotationDecl> m_aNotations = new LinkedHashMap <> ();
  // true if the DTD has an external subset or parameter entity references. Then a reference to an
  // undeclared entity is only a validity error, not a fatal one (WFC Entity Declared), unless the
  // document is standalone
  private boolean m_bHasExternalParts;

  /**
   * Constructor.
   *
   * @param aName
   *        The root element type name from the document type declaration. May not be <code>null</code>.
   */
  public Dtd (@NonNull final XmlName aName)
  {
    m_aName = aName;
  }

  /**
   * @return The root element type name from the document type declaration. Never <code>null</code>.
   */
  @NonNull
  public XmlName getName ()
  {
    return m_aName;
  }

  /**
   * @return The public ID of the external subset or <code>null</code> if there is none.
   */
  @Nullable
  public String getPublicID ()
  {
    return m_sPublicID;
  }

  /**
   * @param s
   *        The public ID of the external subset. May be <code>null</code>.
   */
  public void setPublicID (@Nullable final String s)
  {
    m_sPublicID = s;
  }

  /**
   * @return The system ID of the external subset or <code>null</code> if there is none.
   */
  @Nullable
  public String getSystemID ()
  {
    return m_sSystemID;
  }

  /**
   * @param s
   *        The system ID of the external subset. May be <code>null</code>.
   */
  public void setSystemID (@Nullable final String s)
  {
    m_sSystemID = s;
  }

  /**
   * @return The text of the internal subset (without the brackets) or <code>null</code> if there
   *         is none.
   */
  @Nullable
  public String getInternalSubset ()
  {
    return m_sInternalSubset;
  }

  /**
   * @param s
   *        The text of the internal subset (without the brackets). May be <code>null</code>.
   */
  public void setInternalSubset (@Nullable final String s)
  {
    m_sInternalSubset = s;
  }

  /**
   * @return The complete text of the document type declaration, from <code>&lt;!DOCTYPE</code> to
   *         the closing <code>&gt;</code>, or <code>null</code> if it was not kept.
   */
  @Nullable
  public String getDoctypeText ()
  {
    return m_sDoctypeText;
  }

  /**
   * @param s
   *        The complete text of the document type declaration. May be <code>null</code>.
   */
  public void setDoctypeText (@Nullable final String s)
  {
    m_sDoctypeText = s;
  }

  /**
   * @return <code>true</code> if the DTD has an external subset or parameter entity references
   */
  public boolean hasExternalParts ()
  {
    return m_bHasExternalParts;
  }

  /**
   * @param b
   *        <code>true</code> if the DTD has an external subset or parameter entity references
   */
  public void setHasExternalParts (final boolean b)
  {
    m_bHasExternalParts = b;
  }

  /**
   * @param aName
   *        Element name
   * @return The element type, created if needed. Never <code>null</code>.
   */
  @NonNull
  public DtdElementDecl getOrCreateElement (@NonNull final XmlName aName)
  {
    // An attribute-list declaration may come before the element type declaration (or without one)
    DtdElementDecl ret = m_aElements.get (aName);
    if (ret == null)
    {
      ret = new DtdElementDecl (aName);
      m_aElements.put (aName, ret);
    }
    return ret;
  }

  /**
   * @param aName
   *        Element name
   * @return The element type or <code>null</code> if none was created for the name
   */
  @Nullable
  public DtdElementDecl getElement (@NonNull final XmlName aName)
  {
    return m_aElements.get (aName);
  }

  /**
   * @return The element types in creation order. This is the internal, modifiable map. Never
   *         <code>null</code>.
   */
  @NonNull
  @ReturnsMutableObject ("filled by the DTD scanner")
  public Map <XmlName, DtdElementDecl> getElements ()
  {
    return m_aElements;
  }

  /**
   * @param sName
   *        Entity name
   * @return The general entity with the name or <code>null</code> if none is declared
   */
  @Nullable
  public DtdEntityDecl getGeneralEntity (@NonNull final String sName)
  {
    return m_aGeneralEntities.get (sName);
  }

  /**
   * @param sName
   *        Entity name
   * @return The parameter entity with the name or <code>null</code> if none is declared
   */
  @Nullable
  public DtdEntityDecl getParameterEntity (@NonNull final String sName)
  {
    return m_aParameterEntities.get (sName);
  }

  /**
   * Adds an entity unless one with the same name exists (the first declaration binds).
   *
   * @param aDecl
   *        The entity
   * @return <code>true</code> if added
   */
  public boolean addEntity (@NonNull final DtdEntityDecl aDecl)
  {
    final Map <String, DtdEntityDecl> aMap = aDecl.isParameter () ? m_aParameterEntities : m_aGeneralEntities;
    if (aMap.containsKey (aDecl.getName ()))
      return false;
    aMap.put (aDecl.getName (), aDecl);
    return true;
  }

  /**
   * @return All general entities in declaration order
   */
  @NonNull
  @ReturnsMutableCopy
  public List <DtdEntityDecl> getGeneralEntities ()
  {
    return new ArrayList <> (m_aGeneralEntities.values ());
  }

  /**
   * @param sName
   *        Notation name
   * @return The notation with the name or <code>null</code> if none is declared
   */
  @Nullable
  public DtdNotationDecl getNotation (@NonNull final String sName)
  {
    return m_aNotations.get (sName);
  }

  /**
   * @param aDecl
   *        The notation
   * @return <code>true</code> if added, <code>false</code> if one with the same name exists
   */
  public boolean addNotation (@NonNull final DtdNotationDecl aDecl)
  {
    if (m_aNotations.containsKey (aDecl.getName ()))
      return false;
    m_aNotations.put (aDecl.getName (), aDecl);
    return true;
  }

  /**
   * @return All notations in declaration order
   */
  @NonNull
  @ReturnsMutableCopy
  public List <DtdNotationDecl> getNotations ()
  {
    return new ArrayList <> (m_aNotations.values ());
  }
}
