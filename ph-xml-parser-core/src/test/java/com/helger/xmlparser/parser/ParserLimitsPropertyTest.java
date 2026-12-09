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

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.SAXParseException;

import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;

/**
 * Property based tests of the structural limits of {@link XmlParserSettings} (element depth,
 * attributes per element, name length). The reference is the measure the generator knows from
 * building the document (deepest nesting of open elements, including elements from entity
 * replacement text; largest number of attributes written in one start tag; longest name in
 * characters among element names, attribute names, PI targets and entity names), compared with the
 * documented meaning of the limit: a document is accepted iff the limit is 0 (unlimited) or the
 * measure does not exceed it.
 *
 * @author Philip Helger
 */
public final class ParserLimitsPropertyTest
{
  /** A generated document with its measure and the parser parameters */
  private static final class LimitSample
  {
    private final String m_sXml;
    private final int m_nMeasure;
    private final EParserFlavour m_eFlavour;
    private final int m_nBufferSize;
    private final int m_nChunk;

    LimitSample (@NonNull final String sXml,
                 final int nMeasure,
                 @NonNull final EParserFlavour eFlavour,
                 final int nBufferSize,
                 final int nChunk)
    {
      m_sXml = sXml;
      m_nMeasure = nMeasure;
      m_eFlavour = eFlavour;
      m_nBufferSize = nBufferSize;
      m_nChunk = nChunk;
    }

    @Override
    public String toString ()
    {
      return m_eFlavour + ", buffer " + m_nBufferSize + ", chunk " + m_nChunk + ", measure " + m_nMeasure + ": " + m_sXml;
    }
  }

  /** Name start characters: ASCII and non-ASCII (which take the slow path of the scanner) */
  private static final String NAME_START = "ab_é中";
  /** Further name characters */
  private static final String NAME_CHARS = "az09-.é中ü·";

  /** A setter of one limit */
  @FunctionalInterface
  private interface ILimitSetter
  {
    void set (@NonNull XmlParserSettings aSettings, int nLimit);
  }

  @NonNull
  private static LimitSample _sample (@NonNull final ChoiceSequence aCS, @NonNull final String sXml, final int nMeasure)
  {
    return new LimitSample (sXml,
                            nMeasure,
                            Generators.of (EParserFlavour.values ()).generate (aCS),
                            Generators.ints (1, 64).generate (aCS).intValue (),
                            Generators.ints (1, 9).generate (aCS).intValue ());
  }

  @NonNull
  private static String _name (@NonNull final ChoiceSequence aCS, final int nMaxLength)
  {
    return Generators.strings (NAME_START, 1, 1).generate (aCS) + Generators.strings (NAME_CHARS, 0, nMaxLength - 1).generate (aCS);
  }

  /**
   * Documents with a chain of nested elements, siblings that do not go deeper, and optionally the
   * innermost levels in the replacement text of an entity. The measure is the nesting depth.
   */
  @NonNull
  private static LimitSample _depthDoc (@NonNull final ChoiceSequence aCS)
  {
    final int nDepth = Generators.ints (1, 40).generate (aCS).intValue ();
    // the number of innermost levels that come from the entity "in"
    final int nInEntity = Generators.ints (0, nDepth - 1).generate (aCS).intValue ();
    final StringBuilder aInner = new StringBuilder ();
    final StringBuilder aOuter = new StringBuilder ();
    for (int nLevel = nDepth; nLevel >= 1; nLevel--)
    {
      final StringBuilder aSB = nLevel > nDepth - nInEntity ? aInner : aOuter;
      final String sContent = aSB.toString ();
      aSB.setLength (0);
      aSB.append ("<x>");
      // a sibling one level deeper than this element is never deeper than the chain
      if (nLevel < nDepth && Generators.booleans ().generate (aCS).booleanValue ())
        aSB.append ("<s/>t");
      aSB.append (sContent);
      if (nLevel == nDepth - nInEntity && nInEntity > 0)
        aSB.append ("&in;");
      aSB.append ("</x>");
    }
    final String sXml = (nInEntity > 0 ? "<!DOCTYPE x [<!ENTITY in \"" + aInner + "\">]>" : "") + aOuter;
    return _sample (aCS, sXml, nDepth);
  }

  /** Up to three elements with random numbers of attributes; the measure is the maximum */
  @NonNull
  private static LimitSample _attributeDoc (@NonNull final ChoiceSequence aCS)
  {
    final int nElements = Generators.ints (1, 3).generate (aCS).intValue ();
    final StringBuilder aSB = new StringBuilder ("<r>");
    int nMax = 0;
    for (int i = 0; i < nElements; i++)
    {
      final int nAttrs = Generators.ints (0, 25).generate (aCS).intValue ();
      aSB.append ("<e");
      for (int j = 0; j < nAttrs; j++)
        aSB.append (" a").append (j).append (j % 2 == 0 ? "=\"v\"" : " = 'w&lt;'");
      aSB.append ("/>");
      nMax = Math.max (nMax, nAttrs);
    }
    aSB.append ("</r>");
    return _sample (aCS, aSB.toString (), nMax);
  }

  /**
   * Documents with random element, attribute, PI target and entity names; the measure is the
   * length of the longest name.
   */
  @NonNull
  private static LimitSample _nameDoc (@NonNull final ChoiceSequence aCS)
  {
    int nMax = 0;
    final String sRoot = _name (aCS, 60);
    nMax = Math.max (nMax, sRoot.length ());
    final StringBuilder aDtd = new StringBuilder ();
    final StringBuilder aContent = new StringBuilder ();
    if (Generators.booleans ().generate (aCS).booleanValue ())
    {
      final String sEntity = _name (aCS, 60);
      nMax = Math.max (nMax, sEntity.length ());
      aDtd.append ("<!DOCTYPE ").append (sRoot).append (" [<!ENTITY ").append (sEntity).append (" \"x\">]>");
      aContent.append ('&').append (sEntity).append (';');
    }
    final StringBuilder aStart = new StringBuilder ("<").append (sRoot);
    final Set <String> aAttrNames = new LinkedHashSet <> (Generators.lists ( (IGenerator <String>) aChoices -> _name (aChoices, 60), 0, 3)
                                                                    .generate (aCS));
    for (final String sAttr : aAttrNames)
    {
      nMax = Math.max (nMax, sAttr.length ());
      aStart.append (' ').append (sAttr).append ("=\"1\"");
    }
    final List <String> aChildren = new ArrayList <> (Generators.lists ( (IGenerator <String>) aChoices -> _name (aChoices, 60), 0, 3)
                                                                .generate (aCS));
    for (final String sChild : aChildren)
    {
      nMax = Math.max (nMax, sChild.length ());
      if (Generators.booleans ().generate (aCS).booleanValue ())
        aContent.append ('<').append (sChild).append ("/>");
      else
        aContent.append ("<?").append (sChild).append (" d?>");
    }
    final String sXml = aDtd + aStart.toString () + ">" + aContent + "</" + sRoot + ">";
    return _sample (aCS, sXml, nMax);
  }

  private static void _check (@NonNull final LimitSample aSample,
                              final int nLimit,
                              @NonNull final Consumer <XmlParserSettings> aSettings) throws Exception
  {
    final boolean bExpectAccepted = nLimit == 0 || aSample.m_nMeasure <= nLimit;
    SAXParseException aError = null;
    try
    {
      SaxParseHelper.parse (aSample.m_sXml, aSample.m_eFlavour, aSample.m_nBufferSize, aSample.m_nChunk, aSettings);
    }
    catch (final SAXParseException ex)
    {
      aError = ex;
    }
    if (bExpectAccepted)
    {
      if (aError != null)
        fail ("Expected the document to be accepted with the limit " + nLimit + ", but got: " + aError.getMessage ());
    }
    else
      assertTrue ("Expected a fatal error for the limit " + nLimit + ", but the document was accepted", aError != null);
  }

  /**
   * Checks the documents with a limit at a random distance around their measure, or 0.
   */
  private static void _checkLimit (@NonNull final IGenerator <LimitSample> aDocs, @NonNull final ILimitSetter aSetter)
  {
    new PropertyChecker ().setTries (1000)
                          .forAll (aDocs, Generators.ints (-3, 3), Generators.ints (0, 5), (aSample, aDelta, aUnlimited) -> {
                            final int nLimit = aUnlimited.intValue () == 0 ? 0 : Math.max (1,
                                                                                           aSample.m_nMeasure + aDelta.intValue ());
                            _check (aSample, nLimit, aSettings -> aSetter.set (aSettings.setSecureProcessing (false), nLimit));
                          });
  }

  @Test
  public void testMaxElementDepth ()
  {
    _checkLimit (ParserLimitsPropertyTest::_depthDoc, XmlParserSettings::setMaxElementDepth);
  }

  @Test
  public void testElementAttributeLimit ()
  {
    _checkLimit (ParserLimitsPropertyTest::_attributeDoc, XmlParserSettings::setElementAttributeLimit);
  }

  @Test
  public void testMaxNameLength ()
  {
    _checkLimit (ParserLimitsPropertyTest::_nameDoc, XmlParserSettings::setMaxNameLength);
  }
}
