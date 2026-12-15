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

import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.DOMConfiguration;
import org.w3c.dom.DOMErrorHandler;
import org.w3c.dom.DOMException;
import org.w3c.dom.DOMStringList;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * The DOM configuration of a fast DOM document, used by
 * {@link FastDocument#normalizeDocument()}.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class FastDOMConfiguration implements DOMConfiguration
{
  /** DOM Level 3 parameter "canonical-form": only <code>false</code> is supported. */
  public static final String CANONICAL_FORM = "canonical-form";
  /** DOM Level 3 parameter "cdata-sections": boolean, default <code>true</code>. */
  public static final String CDATA_SECTIONS = "cdata-sections";
  /** DOM Level 3 parameter "check-character-normalization": only <code>false</code> is supported. */
  public static final String CHECK_CHARACTER_NORMALIZATION = "check-character-normalization";
  /** DOM Level 3 parameter "comments": boolean, default <code>true</code>. */
  public static final String COMMENTS = "comments";
  /** DOM Level 3 parameter "datatype-normalization": only <code>false</code> is supported. */
  public static final String DATATYPE_NORMALIZATION = "datatype-normalization";
  /** DOM Level 3 parameter "element-content-whitespace": boolean, default <code>true</code>. */
  public static final String ELEMENT_CONTENT_WHITESPACE = "element-content-whitespace";
  /** DOM Level 3 parameter "entities": boolean, default <code>true</code>. */
  public static final String ENTITIES = "entities";
  /** DOM Level 3 parameter "error-handler": a DOMErrorHandler or <code>null</code>. */
  public static final String ERROR_HANDLER = "error-handler";
  /**
   * DOM Level 3 parameter "infoset": boolean; <code>true</code> sets the infoset parameters, <code>false</code>
   * has no effect.
   */
  public static final String INFOSET = "infoset";
  /** DOM Level 3 parameter "namespaces": boolean, default <code>true</code>. */
  public static final String NAMESPACES = "namespaces";
  /** DOM Level 3 parameter "namespace-declarations": boolean, default <code>true</code>. */
  public static final String NAMESPACE_DECLARATIONS = "namespace-declarations";
  /** DOM Level 3 parameter "normalize-characters": only <code>false</code> is supported. */
  public static final String NORMALIZE_CHARACTERS = "normalize-characters";
  /** DOM Level 3 parameter "split-cdata-sections": boolean, default <code>true</code>. */
  public static final String SPLIT_CDATA_SECTIONS = "split-cdata-sections";
  /** DOM Level 3 parameter "validate": only <code>false</code> is supported. */
  public static final String VALIDATE = "validate";
  /** DOM Level 3 parameter "validate-if-schema": only <code>false</code> is supported. */
  public static final String VALIDATE_IF_SCHEMA = "validate-if-schema";
  /** DOM Level 3 parameter "well-formed": boolean, default <code>true</code>. */
  public static final String WELL_FORMED = "well-formed";

  private static final List <String> PARAMETER_NAMES = List.of (CANONICAL_FORM,
                                                                CDATA_SECTIONS,
                                                                CHECK_CHARACTER_NORMALIZATION,
                                                                COMMENTS,
                                                                DATATYPE_NORMALIZATION,
                                                                ELEMENT_CONTENT_WHITESPACE,
                                                                ENTITIES,
                                                                ERROR_HANDLER,
                                                                INFOSET,
                                                                NAMESPACES,
                                                                NAMESPACE_DECLARATIONS,
                                                                NORMALIZE_CHARACTERS,
                                                                SPLIT_CDATA_SECTIONS,
                                                                VALIDATE,
                                                                VALIDATE_IF_SCHEMA,
                                                                WELL_FORMED);

  private boolean m_bCDataSections = true;
  private boolean m_bComments = true;
  private boolean m_bElementContentWhitespace = true;
  private boolean m_bEntities = true;
  private boolean m_bNamespaces = true;
  private boolean m_bNamespaceDeclarations = true;
  private boolean m_bSplitCDataSections = true;
  private boolean m_bWellFormed = true;
  private DOMErrorHandler m_aErrorHandler;

  FastDOMConfiguration ()
  {}

  @NonNull
  private static String _normalise (@Nullable final String sName)
  {
    if (sName == null)
      throw FastDomHelper.notFound ("The parameter name must not be null");
    return sName.toLowerCase (Locale.ROOT);
  }

  /**
   * @return 1 if the boolean value is supported, 0 if not, -1 if the parameter is unknown or not
   *         boolean
   */
  private static int _isSupportedBoolean (@NonNull final String sName, final boolean bValue)
  {
    switch (sName)
    {
      case CDATA_SECTIONS:
      case COMMENTS:
      case ELEMENT_CONTENT_WHITESPACE:
      case ENTITIES:
      case INFOSET:
      case NAMESPACES:
      case NAMESPACE_DECLARATIONS:
      case SPLIT_CDATA_SECTIONS:
      case WELL_FORMED:
        return 1;
      case CANONICAL_FORM:
      case CHECK_CHARACTER_NORMALIZATION:
      case DATATYPE_NORMALIZATION:
      case NORMALIZE_CHARACTERS:
      case VALIDATE:
      case VALIDATE_IF_SCHEMA:
        return bValue ? 0 : 1;
      default:
        return -1;
    }
  }

  private void _setBoolean (@NonNull final String sName, final boolean bValue)
  {
    switch (sName)
    {
      case CDATA_SECTIONS:
        m_bCDataSections = bValue;
        break;
      case COMMENTS:
        m_bComments = bValue;
        break;
      case ELEMENT_CONTENT_WHITESPACE:
        m_bElementContentWhitespace = bValue;
        break;
      case ENTITIES:
        m_bEntities = bValue;
        break;
      case INFOSET:
        if (bValue)
        {
          m_bCDataSections = false;
          m_bEntities = false;
          m_bNamespaceDeclarations = true;
          m_bWellFormed = true;
          m_bElementContentWhitespace = true;
          m_bComments = true;
          m_bNamespaces = true;
        }
        break;
      case NAMESPACES:
        m_bNamespaces = bValue;
        break;
      case NAMESPACE_DECLARATIONS:
        m_bNamespaceDeclarations = bValue;
        break;
      case SPLIT_CDATA_SECTIONS:
        m_bSplitCDataSections = bValue;
        break;
      case WELL_FORMED:
        m_bWellFormed = bValue;
        break;
      default:
        // the others only support their default value
        break;
    }
  }

  private static boolean _getDefault (@NonNull final String sName)
  {
    switch (sName)
    {
      case CDATA_SECTIONS:
      case COMMENTS:
      case ELEMENT_CONTENT_WHITESPACE:
      case ENTITIES:
      case NAMESPACES:
      case NAMESPACE_DECLARATIONS:
      case SPLIT_CDATA_SECTIONS:
      case WELL_FORMED:
        return true;
      default:
        return false;
    }
  }

  public void setParameter (final String sName, final Object aValue)
  {
    final String sRealName = _normalise (sName);
    if (sRealName.equals (ERROR_HANDLER))
    {
      if (aValue != null && !(aValue instanceof DOMErrorHandler))
        throw FastDomHelper.ex (DOMException.TYPE_MISMATCH_ERR, "The value must be a DOMErrorHandler");
      m_aErrorHandler = (DOMErrorHandler) aValue;
      return;
    }
    // null resets a boolean parameter to its default
    final boolean bValue;
    if (aValue == null)
      bValue = _getDefault (sRealName);
    else
      if (aValue instanceof final Boolean aBool)
        bValue = aBool.booleanValue ();
      else
      {
        // An unknown name is NOT_FOUND_ERR even with a value of the wrong type
        if (_isSupportedBoolean (sRealName, false) < 0)
          throw FastDomHelper.notFound ("The parameter '" + sName + "' is not recognised");
        throw FastDomHelper.ex (DOMException.TYPE_MISMATCH_ERR, "The value of '" + sName + "' must be a Boolean");
      }
    final int nSupported = _isSupportedBoolean (sRealName, bValue);
    if (nSupported < 0)
      throw FastDomHelper.notFound ("The parameter '" + sName + "' is not recognised");
    if (nSupported == 0)
      throw FastDomHelper.notSupported ("The value " + bValue + " of parameter '" + sName + "' is not supported");
    _setBoolean (sRealName, bValue);
  }

  public Object getParameter (final String sName)
  {
    final String sRealName = _normalise (sName);
    switch (sRealName)
    {
      case ERROR_HANDLER:
        return m_aErrorHandler;
      case CDATA_SECTIONS:
        return Boolean.valueOf (m_bCDataSections);
      case COMMENTS:
        return Boolean.valueOf (m_bComments);
      case ELEMENT_CONTENT_WHITESPACE:
        return Boolean.valueOf (m_bElementContentWhitespace);
      case ENTITIES:
        return Boolean.valueOf (m_bEntities);
      case INFOSET:
        return Boolean.valueOf (!m_bCDataSections &&
                                !m_bEntities &&
                                m_bNamespaceDeclarations &&
                                m_bWellFormed &&
                                m_bElementContentWhitespace &&
                                m_bComments &&
                                m_bNamespaces);
      case NAMESPACES:
        return Boolean.valueOf (m_bNamespaces);
      case NAMESPACE_DECLARATIONS:
        return Boolean.valueOf (m_bNamespaceDeclarations);
      case SPLIT_CDATA_SECTIONS:
        return Boolean.valueOf (m_bSplitCDataSections);
      case WELL_FORMED:
        return Boolean.valueOf (m_bWellFormed);
      case CANONICAL_FORM:
      case CHECK_CHARACTER_NORMALIZATION:
      case DATATYPE_NORMALIZATION:
      case NORMALIZE_CHARACTERS:
      case VALIDATE:
      case VALIDATE_IF_SCHEMA:
        return Boolean.FALSE;
      default:
        throw FastDomHelper.notFound ("The parameter '" + sName + "' is not recognised");
    }
  }

  public boolean canSetParameter (final String sName, final Object aValue)
  {
    if (sName == null)
      return false;
    final String sRealName = sName.toLowerCase (Locale.ROOT);
    if (sRealName.equals (ERROR_HANDLER))
      return aValue == null || aValue instanceof DOMErrorHandler;
    if (aValue == null)
      return _isSupportedBoolean (sRealName, false) >= 0;
    if (!(aValue instanceof final Boolean aBool))
      return false;
    return _isSupportedBoolean (sRealName, aBool.booleanValue ()) > 0;
  }

  public DOMStringList getParameterNames ()
  {
    return new FastDOMStringList (PARAMETER_NAMES);
  }

  /**
   * @return The value of the parameter "cdata-sections": <code>true</code> if CDATA sections are kept,
   *         <code>false</code> if they are replaced by text nodes. Default <code>true</code>.
   */
  public boolean isCDataSections ()
  {
    return m_bCDataSections;
  }

  /**
   * @return The value of the parameter "comments": <code>true</code> if comments are kept. Default <code>true</code>.
   */
  public boolean isComments ()
  {
    return m_bComments;
  }

  /**
   * @return The value of the parameter "element-content-whitespace": <code>true</code> if white space in element
   *         content is kept. Default <code>true</code>.
   */
  public boolean isElementContentWhitespace ()
  {
    return m_bElementContentWhitespace;
  }

  /**
   * @return The value of the parameter "entities": <code>true</code> if entity reference nodes are kept,
   *         <code>false</code> if they are replaced by copies of their children. Default <code>true</code>.
   */
  public boolean isEntities ()
  {
    return m_bEntities;
  }

  /**
   * @return The value of the parameter "namespaces": <code>true</code> if namespace fix-up is performed on elements
   *         (only when namespace declarations are kept). Default <code>true</code>.
   */
  public boolean isNamespaces ()
  {
    return m_bNamespaces;
  }

  /**
   * @return The value of the parameter "namespace-declarations": <code>true</code> if namespace declaration attributes
   *         are kept. Default <code>true</code>.
   */
  public boolean isNamespaceDeclarations ()
  {
    return m_bNamespaceDeclarations;
  }

  /**
   * @return The value of the parameter "split-cdata-sections": <code>true</code> by default. The value is
   *         only stored, {@link FastDocument#normalizeDocument()} does not evaluate it.
   */
  public boolean isSplitCDataSections ()
  {
    return m_bSplitCDataSections;
  }

  /**
   * @return The value of the parameter "well-formed": <code>true</code> by default. The value is only stored,
   *         {@link FastDocument#normalizeDocument()} does not evaluate it.
   */
  public boolean isWellFormed ()
  {
    return m_bWellFormed;
  }

  /**
   * @return The value of the parameter "error-handler". May be <code>null</code>.
   */
  @Nullable
  public DOMErrorHandler getErrorHandler ()
  {
    return m_aErrorHandler;
  }
}
