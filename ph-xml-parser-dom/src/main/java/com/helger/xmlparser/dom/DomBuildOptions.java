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
package com.helger.xmlparser.dom;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * The options of a DOM tree builder, matching the switches of
 * {@link javax.xml.parsers.DocumentBuilderFactory}.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class DomBuildOptions
{
  private boolean m_bNamespaceAware;
  private boolean m_bIgnoringElementContentWhitespace;
  private boolean m_bExpandEntityReferences = true;
  private boolean m_bIgnoringComments;
  private boolean m_bCoalescing;

  public DomBuildOptions ()
  {}

  /**
   * @return <code>true</code> if the tree is built with namespace information (local name,
   *         namespace URI, prefix). Default <code>false</code>.
   */
  public boolean isNamespaceAware ()
  {
    return m_bNamespaceAware;
  }

  @NonNull
  public DomBuildOptions setNamespaceAware (final boolean b)
  {
    m_bNamespaceAware = b;
    return this;
  }

  /**
   * @return <code>true</code> if white space in element content is dropped. Default
   *         <code>false</code>.
   */
  public boolean isIgnoringElementContentWhitespace ()
  {
    return m_bIgnoringElementContentWhitespace;
  }

  @NonNull
  public DomBuildOptions setIgnoringElementContentWhitespace (final boolean b)
  {
    m_bIgnoringElementContentWhitespace = b;
    return this;
  }

  /**
   * @return <code>true</code> if entity references are replaced by their content,
   *         <code>false</code> if EntityReference nodes are created. Default <code>true</code>.
   */
  public boolean isExpandEntityReferences ()
  {
    return m_bExpandEntityReferences;
  }

  @NonNull
  public DomBuildOptions setExpandEntityReferences (final boolean b)
  {
    m_bExpandEntityReferences = b;
    return this;
  }

  /**
   * @return <code>true</code> if comments are dropped. Default <code>false</code>.
   */
  public boolean isIgnoringComments ()
  {
    return m_bIgnoringComments;
  }

  @NonNull
  public DomBuildOptions setIgnoringComments (final boolean b)
  {
    m_bIgnoringComments = b;
    return this;
  }

  /**
   * @return <code>true</code> if CDATA sections are converted to text and merged with adjacent
   *         text. Default <code>false</code>.
   */
  public boolean isCoalescing ()
  {
    return m_bCoalescing;
  }

  @NonNull
  public DomBuildOptions setCoalescing (final boolean b)
  {
    m_bCoalescing = b;
    return this;
  }
}
