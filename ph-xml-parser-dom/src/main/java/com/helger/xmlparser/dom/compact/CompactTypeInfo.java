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

import org.w3c.dom.TypeInfo;

import com.helger.annotation.concurrent.Immutable;

/**
 * The empty type information (no schema types in the compact DOM).
 *
 * @author Philip Helger
 */
@Immutable
final class CompactTypeInfo implements TypeInfo
{
  static final CompactTypeInfo NONE = new CompactTypeInfo ();

  private CompactTypeInfo ()
  {}

  public String getTypeName ()
  {
    return null;
  }

  public String getTypeNamespace ()
  {
    return null;
  }

  public boolean isDerivedFrom (final String sTypeNamespaceArg, final String sTypeNameArg, final int nDerivationMethod)
  {
    return false;
  }
}
