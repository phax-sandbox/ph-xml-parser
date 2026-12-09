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

import org.jspecify.annotations.Nullable;
import org.w3c.dom.UserDataHandler;

import com.helger.annotation.concurrent.Immutable;

/**
 * One user data entry of a node.
 *
 * @author Philip Helger
 */
@Immutable
final class FastUserData
{
  final Object m_aData;
  final UserDataHandler m_aHandler;

  FastUserData (@Nullable final Object aData, @Nullable final UserDataHandler aHandler)
  {
    m_aData = aData;
    m_aHandler = aHandler;
  }
}
