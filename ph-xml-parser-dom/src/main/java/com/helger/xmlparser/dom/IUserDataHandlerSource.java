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

import org.jspecify.annotations.Nullable;
import org.w3c.dom.Node;
import org.w3c.dom.UserDataHandler;

/**
 * A node of one of the DOM flavours that can call its own {@link UserDataHandler}s. Used when a node
 * is copied into a document of another flavour (e.g. a compact node imported into a fast document),
 * where the copying code cannot reach the user data of the source node otherwise. Internal API.
 *
 * @author Philip Helger
 */
public interface IUserDataHandlerSource
{
  /**
   * Calls the user data handlers of this node.
   *
   * @param aDst
   *        The new node or <code>null</code>
   * @param nOperation
   *        One of the {@link UserDataHandler} constants
   */
  void callUserDataHandlers (@Nullable Node aDst, short nOperation);
}
