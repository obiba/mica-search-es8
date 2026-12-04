/*
 * Copyright (c) 2026 OBiBa. All rights reserved.
 *
 * This program and the accompanying materials
 * are made available under the terms of the GNU Public License v3.0.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package org.obiba.es.mica.mapping;

import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.ReadContext;
import org.elasticsearch.common.Strings;
import org.junit.Test;
import org.obiba.mica.spi.search.ConfigurationProvider;
import org.obiba.opal.core.domain.taxonomy.Taxonomy;
import org.obiba.opal.core.domain.taxonomy.Vocabulary;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.easymock.EasyMock.expect;
import static org.easymock.EasyMock.niceMock;
import static org.easymock.EasyMock.replay;

/**
 * Mappings built from the core taxonomies: the id vocabulary has no field attribute and must still be mapped as a
 * keyword (Mica aggregates on it to join studies and networks), while acronym and name get the sort sub-field.
 */
public class IndexConfigurationMappingTest {

  @Test
  public void test_study_mapping_has_keyword_id_and_sortable_acronym() throws Exception {
    ConfigurationProvider provider = provider(coreTaxonomy("Mica_study"));
    ReadContext mapping = JsonPath.parse(Strings.toString(new StudyIndexConfiguration(provider).createMappingProperties()));

    assertKeywordId(mapping);
    assertSortable(mapping, "acronym");
    assertSortable(mapping, "name");
  }

  @Test
  public void test_network_mapping_has_keyword_id_and_sortable_acronym() throws Exception {
    ConfigurationProvider provider = provider(coreTaxonomy("Mica_network"));
    ReadContext mapping = JsonPath.parse(Strings.toString(new NetworkIndexConfiguration(provider).createMappingProperties()));

    assertKeywordId(mapping);
    assertSortable(mapping, "acronym");
    assertSortable(mapping, "name");
  }

  @Test
  public void test_network_mapping_has_analyzed_member_full_names() throws Exception {
    ConfigurationProvider provider = provider(coreTaxonomy("Mica_network"));
    ReadContext mapping = JsonPath.parse(Strings.toString(new NetworkIndexConfiguration(provider).createMappingProperties()));

    assertAnalyzedFreeText(mapping, "memberships.investigator.person.fullName");
    assertAnalyzedFreeText(mapping, "memberships.contact.person.fullName");
  }

  @Test
  public void test_study_mapping_has_analyzed_member_full_names() throws Exception {
    ConfigurationProvider provider = provider(coreTaxonomy("Mica_study"));
    ReadContext mapping = JsonPath.parse(Strings.toString(new StudyIndexConfiguration(provider).createMappingProperties()));

    assertAnalyzedFreeText(mapping, "memberships.investigator.person.fullName");
    assertAnalyzedFreeText(mapping, "memberships.contact.person.fullName");
  }

  /**
   * A static string vocabulary without terms is a keyword that skips long values, with an analyzed sub-field that
   * RQL finds the same way as ESIndexer.IndexFieldMappingImpl.isAnalyzed does.
   */
  private static void assertAnalyzedFreeText(ReadContext mapping, String field) {
    String path = "$.properties." + field.replace(".", ".properties.");
    assertThat(mapping.<String>read(path + ".type")).isEqualTo("keyword");
    assertThat(mapping.<Integer>read(path + ".ignore_above")).isEqualTo(256);
    assertThat(mapping.<String>read(path + ".fields.analyzed.type")).isEqualTo("text");
    assertThat(mapping.<String>read(path + ".fields.analyzed.analyzer")).isEqualTo("mica_index_analyzer");
    assertThat(mapping.<String>read(path + ".fields.analyzed.search_analyzer")).isEqualTo("mica_search_analyzer");
    assertThat(mapping.<List<Object>>read(String.format("$..%s..analyzed", field.replaceAll("\\.", ".."))))
        .isNotEmpty();
  }

  private static void assertKeywordId(ReadContext mapping) {
    assertThat(mapping.<String>read("$.properties.id.type")).isEqualTo("keyword");
  }

  private static void assertSortable(ReadContext mapping, String field) {
    assertThat(mapping.<String>read("$.properties." + field + ".properties.en.type")).isEqualTo("keyword");
    assertThat(mapping.<String>read("$.properties." + field + ".properties.en.fields.sort.normalizer"))
        .isEqualTo("lowercase_normalizer");
  }

  /**
   * The id, name, investigator and contact vocabularies as in the Mica core taxonomies (mica-study.yml,
   * mica-network.yml).
   */
  private static Taxonomy coreTaxonomy(String name) {
    Taxonomy taxonomy = new Taxonomy(name);
    taxonomy.addVocabulary(vocabulary("id", Map.of("static", "true", "type", "keyword")));
    taxonomy.addVocabulary(vocabulary("name", Map.of("field", "name", "alias", "name", "static", "true",
        "localized", "true", "hidden", "true")));
    taxonomy.addVocabulary(vocabulary("investigator", Map.of("field", "memberships.investigator.person.fullName",
        "alias", "memberships-investigator-person-fullName", "static", "true", "type", "string")));
    taxonomy.addVocabulary(vocabulary("contact", Map.of("field", "memberships.contact.person.fullName",
        "alias", "memberships-contact-person-fullName", "static", "true", "type", "string")));
    return taxonomy;
  }

  private static Vocabulary vocabulary(String name, Map<String, String> attributes) {
    Vocabulary vocabulary = new Vocabulary();
    vocabulary.setName(name);
    vocabulary.setAttributes(Maps.newHashMap(attributes));
    return vocabulary;
  }

  private static ConfigurationProvider provider(Taxonomy taxonomy) {
    ConfigurationProvider provider = niceMock(ConfigurationProvider.class);
    expect(provider.getLocales()).andStubReturn(Lists.newArrayList("en"));
    expect(provider.getRoles()).andStubReturn(Lists.newArrayList("investigator", "contact"));
    expect(provider.getStudyTaxonomy()).andStubReturn(taxonomy);
    expect(provider.getNetworkTaxonomy()).andStubReturn(taxonomy);
    replay(provider);
    return provider;
  }
}
