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
package com.helger.xmlparser.parser;

import static org.junit.Assert.assertArrayEquals;

import org.junit.Test;

/**
 * Test class for class {@link StringSplitHelper}.
 *
 * @author Philip Helger
 */
public final class StringSplitHelperTest
{
  @Test
  public void testGetExploded ()
  {
    assertArrayEquals (new String [] { "" }, StringSplitHelper.getExploded (' ', ""));
    assertArrayEquals (new String [] { "a" }, StringSplitHelper.getExploded (' ', "a"));
    assertArrayEquals (new String [] { "a", "b", "c" }, StringSplitHelper.getExploded (' ', "a b c"));
    assertArrayEquals (new String [] { "", "a", "", "b", "" }, StringSplitHelper.getExploded ('/', "/a//b/"));
    assertArrayEquals (new String [] { "", "" }, StringSplitHelper.getExploded (',', ","));
    // no regular expression
    assertArrayEquals (new String [] { "a", "b" }, StringSplitHelper.getExploded ('.', "a.b"));
  }
}
