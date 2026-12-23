PREFIX act: <https://example.org/activity#> PREFIX owl: <http://www.w3.org/2002/07/owl#> PREFIX rdfs: <http://www.w3.org/2000/01/rdf-schema#>
INSERT { ?kind rdfs:subClassOf [ a owl:Restriction ; owl:onProperty ?prov ; owl:someValuesFrom ?other ] }
WHERE  { ?term act:inProv ?prov . ?kind rdfs:subClassOf act:Activity ; ?term ?other }
