# Rapport — intégration du micro-service MS-IA

## Architecture et modèle

MS-IA (port 8084) s’enregistre dans Eureka sous le nom `MS-IA` et est publié par
la Gateway sur `/ia/**`. Il récupère clients, commandes et produits par trois clients
OpenFeign, sans URL métier codée en dur. Seul MS-IA appelle Ollama. Le modèle retenu
est `qwen2.5:0.5b`, léger et exécutable localement sur CPU; aucune clé distante n’est
nécessaire. Son principal compromis est une qualité de génération et un suivi
d’instructions inférieurs à ceux de modèles plus grands.

Les prompts sont stockés sous `src/main/resources/prompts`. La recommandation et
l’analyse sont converties en DTO typés. Les produits recommandés sont recoupés avec le
catalogue reçu de MS-Produit : tout identifiant absent est éliminé. La description est
limitée à 80 mots.

## Configuration et enregistrement Eureka

Le nom applicatif `ms-ia` est déclaré dans `application.yaml` et dans Compose.
Il permet au client Config de charger `ms-ia.yaml`, où sont centralisés le port,
Ollama, Feign, Eureka, la résilience et Actuator. Eureka expose le service sous
`MS-IA`, nom utilisé par la route de la Gateway.

Les services et le contrôleur utilisent `@RequiredArgsConstructor` pour générer
l’injection par constructeur des dépendances `final`. `IAProperties` est un `record`
de configuration immuable pour les paramètres IA. Le pool asynchrone dédié est
sélectionné explicitement avec `@Qualifier("llmTaskExecutor")`, car Spring expose
plusieurs beans de type `TaskExecutor`.

Après reconstruction de Config Server et de l’image MS-IA, vérifier dans les journaux
le chargement de `ms-ia.yaml` et dans Eureka l’enregistrement `MS-IA` au
statut `UP`.

## Tolérance aux pannes et délais

Chaque génération utilise le circuit breaker `llm` et un time limiter de 30 secondes.
Si Ollama échoue ou dépasse ce délai, les endpoints retournent des réponses de repli :
produits disponibles les plus commandés (hors achats du client), description générique,
ou analyse fondée sur un seuil de montant configurable. Les appels Feign métier ont
des délais distincts de 2 secondes. La Gateway réserve un délai de réponse de 75
secondes à la route IA pour laisser le temps au modèle sur CPU.

La température est fixée à 0,2 (donc inférieure ou égale à 0,3) afin de réduire la
variabilité, en particulier lors de l’analyse de commandes. Cela ne garantit toutefois
pas une décision correcte : une sortie structurée ou une justification générée peut
contenir des erreurs. Les hallucinations restent possibles, d’où la validation des IDs
sur le catalogue. Le modèle local évite un coût d’API par requête, mais implique le coût
de calcul, de mémoire et une latence pouvant atteindre plusieurs dizaines de secondes.

## Bonus : cache et observabilité

Les descriptions générées sont mises en cache en mémoire par produit (ID, libellé,
catégorie et prix). Les réponses de repli ne sont pas mises en cache. Les métriques
Micrometer `llm.tokens` (types prompt, completion et total) et
`llm.request.duration` (opération et résultat) sont disponibles via `/actuator/metrics`.
Prometheus les collecte depuis `/actuator/prometheus`; Grafana fournit le dashboard
`MS-IA / MS-IA - metriques LLM`. Le cache en mémoire est vidé au redémarrage du service.

## Vérification et limites

Les tests utilisent des doubles Mockito et ne nécessitent pas de serveur Ollama. Les
tests de service vérifient l’exclusion des produits inconnus et le repli en cas d’échec
du LLM; les tests MVC vérifient les réponses 200 et 404. La démonstration réelle doit
également vérifier la réponse `source=LLM`, le repli avec Ollama arrêté et l’état
`OPEN` du circuit breaker. Le pipeline vérifie le module puis
construit et publie l’image Docker lorsque les secrets `DOCKER_USERNAME` et
`DOCKER_PASSWORD` sont configurés dans le dépôt GitHub.

Les DTO du service IA sont des classes Java classiques, avec constructeurs, getters et
setters générés par Lombok. Leur constructeur sans argument et leurs accesseurs
facilitent la désérialisation JSON par Spring et Spring AI; `equals`, `hashCode` et
`toString` sont également générés pour limiter le code répétitif.
