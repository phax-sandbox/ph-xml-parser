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
import com.helger.annotation.style.ReturnsMutableObject;
import com.helger.xmlparser.parser.XmlName;

/**
 * An element type: its declaration (if any) and its attribute declarations. The {@link Dtd} keeps
 * it in a map by the interned {@link XmlName} of the element.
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
  // Only the first ID and the first NOTATION attribute are kept: a second one is a validity error
  // (VCs One ID per Element Type, One Notation Per Element Type), reported by the DTD scanner
  private DtdAttributeDecl m_aIDAttr;
  private DtdAttributeDecl m_aNotationAttr;
  // true if at least one attribute has a default value or a tokenized type
  private boolean m_bNeedsAttrProcessing;

  /**
   * Constructor for an element type that is not yet declared.
   *
   * @param aName
   *        Element name. May not be <code>null</code>.
   */
  public DtdElementDecl (@NonNull final XmlName aName)
  {
    m_aName = aName;
  }

  /**
   * @return The element name. Never <code>null</code>.
   */
  @NonNull
  public XmlName getName ()
  {
    return m_aName;
  }

  /**
   * @return The content type, {@link EDtdContentType#UNDECLARED} if there is no element type declaration.
   *         Never <code>null</code>.
   */
  @NonNull
  public EDtdContentType getContentType ()
  {
    return m_eContentType;
  }

  /**
   * @return <code>true</code> if there is an element type declaration for this element
   */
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

  /**
   * @return The model for element content, <code>null</code> otherwise
   */
  @Nullable
  public DtdContentParticle getModel ()
  {
    return m_aModel;
  }

  /**
   * @return The element names of mixed content, <code>null</code> otherwise
   */
  @Nullable
  @ReturnsMutableObject
  public List <XmlName> getMixedNames ()
  {
    return m_aMixedNames;
  }

  /**
   * @return The model as SAX DeclHandler reports it, <code>null</code> if not declared
   */
  @Nullable
  public String getModelString ()
  {
    return m_sModelString;
  }

  /**
   * @return <code>true</code> if declared in the external subset or a parameter entity
   */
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
    // Built lazily: only needed when an element of this type is validated
    if (m_aAutomaton == null && m_aModel != null)
      m_aAutomaton = new DtdContentAutomaton (m_aModel);
    return m_aAutomaton;
  }

  /**
   * @return The attribute declarations in declaration order. This is the internal, modifiable list.
   *         Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableObject ("filled by the DTD scanner")
  public List <DtdAttributeDecl> getAttributes ()
  {
    return m_aAttrs;
  }

  /**
   * @return The number of attribute declarations
   */
  public int getAttributeCount ()
  {
    return m_aAttrs.size ();
  }

  /**
   * @return <code>true</code> if at least one attribute has a default value or a tokenized type
   */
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
    // Linear search by identity: names are interned and elements declare few attributes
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
    // Lets the scanner skip defaulting and normalisation for elements that need neither
    if (aDecl.hasDefaultValue () || aDecl.getType ().isTokenized ())
      m_bNeedsAttrProcessing = true;
    return true;
  }

  /**
   * @return The declaration of the attribute of type ID or <code>null</code> if there is none
   */
  @Nullable
  public DtdAttributeDecl getIDAttribute ()
  {
    return m_aIDAttr;
  }

  /**
   * @param aDecl
   *        The declaration of the attribute of type ID. May be <code>null</code>.
   */
  public void setIDAttribute (@Nullable final DtdAttributeDecl aDecl)
  {
    m_aIDAttr = aDecl;
  }

  /**
   * @return The declaration of the attribute of type NOTATION or <code>null</code> if there is none
   */
  @Nullable
  public DtdAttributeDecl getNotationAttribute ()
  {
    return m_aNotationAttr;
  }

  /**
   * @param aDecl
   *        The declaration of the attribute of type NOTATION. May be <code>null</code>.
   */
  public void setNotationAttribute (@Nullable final DtdAttributeDecl aDecl)
  {
    m_aNotationAttr = aDecl;
  }
}
