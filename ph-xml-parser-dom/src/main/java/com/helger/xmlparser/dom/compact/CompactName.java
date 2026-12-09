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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;

/**
 * An entry of the name table of a compact document. For a document built without namespace
 * awareness, prefix, local name and namespace URI are <code>null</code> (as DOM Level 1 nodes).
 *
 * @author Philip Helger
 */
@Immutable
final class CompactName
{
  final String m_sQName;
  final String m_sPrefix;
  final String m_sLocalName;
  final String m_sNamespaceURI;

  CompactName (@NonNull final String sQName,
               @Nullable final String sPrefix,
               @Nullable final String sLocalName,
               @Nullable final String sNamespaceURI)
  {
    m_sQName = sQName;
    m_sPrefix = sPrefix;
    m_sLocalName = sLocalName;
    m_sNamespaceURI = sNamespaceURI;
  }
}
