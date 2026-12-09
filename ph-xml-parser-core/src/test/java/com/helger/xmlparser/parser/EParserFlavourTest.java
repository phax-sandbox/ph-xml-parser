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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

/**
 * Tests of {@link EParserFlavour}.
 *
 * @author Philip Helger
 */
public final class EParserFlavourTest
{
  @Test
  public void testValues ()
  {
    assertEquals (2, EParserFlavour.values ().length);
    assertSame (EParserFlavour.FAST, EParserFlavour.valueOf ("FAST"));
    assertSame (EParserFlavour.COMPACT, EParserFlavour.valueOf ("COMPACT"));
    assertEquals ("fast", EParserFlavour.FAST.getDisplayName ());
    assertEquals ("compact", EParserFlavour.COMPACT.getDisplayName ());
  }

  @Test
  public void testSizes ()
  {
    // the values documented in docs/design.md
    assertEquals (64 * 1024, EParserFlavour.FAST.getCharBufferSize ());
    assertEquals (64 * 1024, EParserFlavour.FAST.getByteBufferSize ());
    assertEquals (1024, EParserFlavour.FAST.getSymbolTableCapacity ());
    assertEquals (16 * 1024, EParserFlavour.FAST.getSymbolTableRetained ());
    assertEquals (4 * 1024, EParserFlavour.COMPACT.getCharBufferSize ());
    assertEquals (4 * 1024, EParserFlavour.COMPACT.getByteBufferSize ());
    assertEquals (128, EParserFlavour.COMPACT.getSymbolTableCapacity ());
    assertEquals (1024, EParserFlavour.COMPACT.getSymbolTableRetained ());
    // the compact flavour never uses more than the fast one
    assertTrue (EParserFlavour.COMPACT.getCharBufferSize () < EParserFlavour.FAST.getCharBufferSize ());
    assertTrue (EParserFlavour.COMPACT.getByteBufferSize () < EParserFlavour.FAST.getByteBufferSize ());
    assertTrue (EParserFlavour.COMPACT.getSymbolTableCapacity () < EParserFlavour.FAST.getSymbolTableCapacity ());
    assertTrue (EParserFlavour.COMPACT.getSymbolTableRetained () < EParserFlavour.FAST.getSymbolTableRetained ());
  }

  @Test
  public void testSameTokensInBothFlavours () throws Exception
  {
    final String sXml = "<?xml version='1.0'?><!DOCTYPE r [<!ENTITY e 'x<b/>'><!ATTLIST r d CDATA 'v'>]>" +
                        "<r a='1'>t&e;<![CDATA[c]]><!--k--><?p d?></r>";
    final List <String> aFast = ScannerTestHelper.tokens (new XmlParserSettings ().setFlavour (EParserFlavour.FAST), sXml);
    final List <String> aCompact = ScannerTestHelper.tokens (new XmlParserSettings ().setFlavour (EParserFlavour.COMPACT), sXml);
    assertEquals (aFast, aCompact);
  }
}
