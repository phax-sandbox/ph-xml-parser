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
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.parser.XmlName;

/**
 * An element type: its declaration (if any) and its attribute declarations. It is attached to the
 * {@link XmlName} of the element, so the scanner finds it without a map lookup.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class DtdElementDecl
{
  private final XmlName m_aName;
  private EDtdContentType m_eContentType = EDtdContentType.UNDECLARED;
  private DtdContentParticle m_aModel;
  private List <XmlName> m_aMixedNames;
  private String m_sModelString;
  private DtdContentAutomaton m_aAutomaton;
  private boolean m_bExternal;
  private final List <DtdAttributeDecl> m_aAttrs = new ArrayList <> ();
  private DtdAttributeDecl m_aIDAttr;
  private DtdAttributeDecl m_aNotationAttr;
  // true if at least one attribute has a default value or a tokenized type
  private boolean m_bNeedsAttrProcessing;

  public DtdElementDecl (@NonNull final XmlName aName)
  {
    m_aName = aName;
  }

  @NonNull
  public XmlName getName ()
  {
    return m_aName;
  }

  @NonNull
  public EDtdContentType getContentType ()
  {
    return m_eContentType;
  }

  public boolean isDeclared ()
  {
    return m_eContentType != EDtdContentType.UNDECLARED;
  }

  /**
   * @return <code>true</code> if the element has element content (white space is ignorable)
   */
  public boolean hasElementContent ()
  {
    return m_eContentType == EDtdContentType.CHILDREN;
  }

  /**
   * Sets the declaration.
   *
   * @param eType
   *        Content type
   * @param aModel
   *        The model for element content, <code>null</code> otherwise
   * @param aMixedNames
   *        The element names of mixed content, <code>null</code> otherwise
   * @param sModelString
   *        The model as SAX DeclHandler reports it
   * @param bExternal
   *        <code>true</code> if declared in the external subset or a parameter entity
   */
  public void setDeclaration (@NonNull final EDtdContentType eType,
                              @Nullable final DtdContentParticle aModel,
                              @Nullable final List <XmlName> aMixedNames,
                              @NonNull final String sModelString,
                              final boolean bExternal)
  {
    m_eContentType = eType;
    m_aModel = aModel;
    m_aMixedNames = aMixedNames;
    m_sModelString = sModelString;
    m_bExternal = bExternal;
  }

  @Nullable
  public DtdContentParticle getModel ()
  {
    return m_aModel;
  }

  @Nullable
  public List <XmlName> getMixedNames ()
  {
    return m_aMixedNames;
  }

  @Nullable
  public String getModelString ()
  {
    return m_sModelString;
  }

  public boolean isExternal ()
  {
    return m_bExternal;
  }

  /**
   * @return The automaton of element content, created on first use. <code>null</code> for other
   *         content types.
   */
  @Nullable
  public DtdContentAutomaton getAutomaton ()
  {
    if (m_aAutomaton == null && m_aModel != null)
      m_aAutomaton = new DtdContentAutomaton (m_aModel);
    return m_aAutomaton;
  }

  @NonNull
  public List <DtdAttributeDecl> getAttributes ()
  {
    return m_aAttrs;
  }

  public int getAttributeCount ()
  {
    return m_aAttrs.size ();
  }

  public boolean needsAttributeProcessing ()
  {
    return m_bNeedsAttrProcessing;
  }

  /**
   * @param aName
   *        The attribute name
   * @return The declaration or <code>null</code>
   */
  @Nullable
  public DtdAttributeDecl getAttribute (@NonNull final XmlName aName)
  {
    for (final DtdAttributeDecl aDecl : m_aAttrs)
      if (aDecl.getName () == aName)
        return aDecl;
    return null;
  }

  /**
   * Adds an attribute declaration unless one for the same name exists (the first one binds).
   *
   * @param aDecl
   *        The declaration
   * @return <code>true</code> if it was added
   */
  public boolean addAttribute (@NonNull final DtdAttributeDecl aDecl)
  {
    if (getAttribute (aDecl.getName ()) != null)
      return false;
    m_aAttrs.add (aDecl);
    if (aDecl.hasDefaultValue () || aDecl.getType ().isTokenized ())
      m_bNeedsAttrProcessing = true;
    return true;
  }

  @Nullable
  public DtdAttributeDecl getIDAttribute ()
  {
    return m_aIDAttr;
  }

  public void setIDAttribute (@Nullable final DtdAttributeDecl aDecl)
  {
    m_aIDAttr = aDecl;
  }

  @Nullable
  public DtdAttributeDecl getNotationAttribute ()
  {
    return m_aNotationAttr;
  }

  public void setNotationAttribute (@Nullable final DtdAttributeDecl aDecl)
  {
    m_aNotationAttr = aDecl;
  }
}
