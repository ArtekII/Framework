# Framework

## Instances des contrôleurs

Au démarrage, `FrontControllerListener` crée une instance de chaque classe
`@Controller`, avec son constructeur sans paramètre. Les instances sont publiées
dans une map non modifiable du `ServletContext`, sous la clé `"controllers"`
(`FrontControllerListener.CONTROLLERS_ATTRIBUTE`). Toutes les requêtes et toutes
les méthodes d'une même classe réutilisent cette instance. Un redéploiement crée
de nouvelles instances ; l'arrêt retire le registre du contexte.

Un contrôleur est partagé entre les utilisateurs et peut exécuter plusieurs
requêtes simultanément. Les données de requête, l'utilisateur et sa session
doivent rester dans les paramètres et les variables locales. Les champs servant
à partager des services doivent être adaptés aux accès concurrents.

## Session utilisateur

Le framework injecte `autumn.mapping.MySession` dans les paramètres des méthodes
du contrôleur. Les paramètres `MySession` d'un même appel partagent la même
instance ; chaque appel dispose de son propre objet lié à sa session HTTP.
L'injection dans les champs est supprimée. Un champ `MySession`, privé, hérité
ou statique, empêche le démarrage avec un message demandant de le remplacer par
un paramètre. Cela évite de partager la session d'un utilisateur dans le contrôleur.

```java
import autumn.annotation.Controller;
import autumn.annotation.UrlMapping;
import autumn.mapping.MySession;

@Controller
public class ProfilController {
    @UrlMapping("/profil")
    public String profil(MySession session) {
        session.setAttribute("nom", "Alice");
        return (String) session.getAttribute("nom");
    }

    @UrlMapping(value = "/deconnexion", method = "POST")
    public String deconnexion(MySession session) {
        session.invalidate();
        return "Déconnecté";
    }
}
```


Ajouter `autumn.annotation.Auth` sur chaque méthode qui exige une connexion :

```java
import autumn.annotation.Auth;
import autumn.annotation.UrlMapping;
import autumn.mapping.MySession;

@Auth
@UrlMapping("/espace-prive")
public String espacePrive(MySession session) {
    return "Bonjour " + session.getAttribute(Auth.USER_ATTRIBUTE);
}
```

Après validation des identifiants par l'application, enregistrer l'utilisateur
validé dans la session avec la clé `Auth.USER_ATTRIBUTE`, dont la valeur est
`"auth.user"` :

```java
session.setAttribute(Auth.USER_ATTRIBUTE, utilisateurValide);
```

Le framework fournit le contrôle d'accès ; l'application reste responsable de
vérifier les identifiants. Un paramètre de requête nommé `auth.user` ne donne
aucun accès. Une session existante sans cet attribut reste anonyme.

À chaque requête, avant de lire les paramètres et d'appeler la méthode, le servlet consulte
la session existante via `getSession(false)`. Une méthode annotée `@Auth` renvoie
HTTP **401** si la session est absente, expirée ou sans utilisateur authentifié.
La réponse contient un message en texte ; avec `@WebApiRest`, elle contient un
objet JSON avec une propriété `error`. Aucune session n'est créée par ce contrôle.
Une méthode sans `@Auth` reste publique. Le contrôle s'applique aussi aux routes POST.

Pour retirer l'authentification, supprimer `Auth.USER_ATTRIBUTE` ou appeler
`session.invalidate()` pour détruire toute la session. Les requêtes suivantes
vers les méthodes protégées sont alors refusées.

## Autorisation par rôle

Pour associer une méthode à un rôle, préciser `roles` sur `@Auth` :

```java
@Auth(roles = "ADMIN")
@UrlMapping("/administration")
public String administration() {
    return "Accès administrateur autorisé";
}

@Auth(roles = {"USER", "ADMIN"})
@UrlMapping("/documents")
public String documents() {
    return "Accès autorisé à USER ou ADMIN";
}
```

Après validation des identifiants, l'application enregistre l'utilisateur et son
rôle en session. Le rôle doit provenir des données validées côté serveur :

```java
session.setAttribute(Auth.USER_ATTRIBUTE, utilisateurValide);
session.setAttribute(Auth.ROLE_ATTRIBUTE, "ADMIN"); // clé : auth.role
```

`Auth.ROLE_ATTRIBUTE` contient un rôle sous forme de `String`. Une méthode peut
accepter plusieurs rôles : une seule correspondance suffit. La comparaison est
exacte et sensible à la casse ; `ADMIN` n'accorde pas automatiquement `USER`.

- Sans utilisateur authentifié : HTTP **401**, même si un rôle est présent.
- Utilisateur authentifié avec un rôle absent, mal typé ou non autorisé : HTTP **403**.
- Utilisateur authentifié avec un rôle autorisé : exécution de la méthode.
- `@Auth` sans `roles` conserve son comportement : seule la connexion est exigée.

Le contrôle précède la lecture des paramètres et l'appel de la méthode,
en GET comme en POST. Avec `@WebApiRest`, les refus 401 et 403 sont rendus en JSON.
Un paramètre HTTP `auth.role=ADMIN` ne modifie pas le rôle en session. Lors d'un
changement d'utilisateur, remplacer aussi son rôle pour ne pas conserver celui
de la connexion précédente ; `invalidate()` efface les deux à la déconnexion.

## Réponses JSON

Ajouter `@WebApiRest` sur une méthode de controller, en plus de `@UrlMapping`.
Le framework ne fait alors aucun dispatch vers une vue :

- Un objet, une liste ou une valeur primitive est converti en JSON par Gson.
- Une `String` est envoyée telle quelle : elle doit contenir du JSON valide, déjà préparé par le développeur.
- Un retour `null` produit le JSON `null`.
- Une exception produit une réponse HTTP 500 avec un corps JSON.

```java
@UrlMapping("/employes")
@WebApiRest
public List<Employe> employes() {
    return service.findAll(); // Le framework convertit la liste en JSON.
}

@UrlMapping("/statut")
@WebApiRest
public String statut() {
    return "{\"ok\":true}"; // JSON déjà préparé, sans double conversion.
}
```

Pour renvoyer une simple chaîne JSON, inclure ses guillemets JSON :
`return "\"bonjour\"";`. `return "bonjour";` ne contient pas du JSON valide.
Sans `@WebApiRest`, le traitement habituel, notamment `ModelAndView`, reste utilisé.

Placer `gson-2.14.0.jar` dans `lib/` pour compiler avec `make-jar.sh`, puis
déployer ce même JAR dans `WEB-INF/lib` de l'application avec `autumn.jar`.
L'API Jakarta Servlet doit être disponible à la compilation ; Tomcat la fournit
à l'exécution. Le script ne regroupe pas les dépendances dans `autumn.jar`.
Documentation Gson : https://google.github.io/gson/UserGuide.html

- Il faut avoir le fichier jar du servlet disponible dans votre tomcat ou l'avoir dans un dossier lib localement

## Statuts HTTP, en-têtes, cookies et redirections

Retourner `autumn.mapping.HttpResponse` pour personnaliser la réponse. Son corps
suit le rendu habituel : JSON avec `@WebApiRest`, vue avec `ModelAndView`, texte
sinon. Les réponses 204, 205 et 304 ne produisent aucun corps.

```java
@WebApiRest
@UrlMapping(value = "/creation", method = "POST")
public HttpResponse creation() {
    Cookie cookie = new Cookie("theme", "dark");
    cookie.setHttpOnly(true);
    cookie.setSecure(true);
    cookie.setPath("/");
    return new HttpResponse(Map.of("created", true))
        .status(201)
        .header("Location", "/documents/42")
        .header("Cache-Control", "no-store")
        .cookie(cookie);
}
```

`header` remplace les valeurs du même nom ; `addHeader` ajoute une valeur.
Utiliser `cookie` pour chaque cookie (API Jakarta `Cookie`, avec ses options
`Path`, `MaxAge`, `HttpOnly`, `Secure`, etc.). Une redirection termine le rendu,
y compris pour une méthode `@WebApiRest` :

```java
@UrlMapping(value = "/logout", method = "POST")
public HttpResponse logout(MySession session) {
    session.invalidate();
    return HttpResponse.redirect("/login", 303);
}
```

`redirect(url)` utilise 302 ; les codes 301, 302, 303, 307 et 308 sont acceptés.
Les URL sont transmises au conteneur via `encodeRedirectURL` ; utiliser le chemin
avec le contexte de l'application si elle n'est pas déployée à la racine.

## Rotation de session après connexion

Avec le `MySession` injecté, `setAttribute(Auth.USER_ATTRIBUTE, utilisateurValide)`
change automatiquement l'identifiant HTTP **avant** d'enregistrer l'utilisateur.
Les autres attributs sont conservés. Effectuer cet appel uniquement après
validation des identifiants et remplacer aussi le rôle avec la valeur validée
côté serveur. Chaque affectation non nulle à cette clé effectue une rotation.

`session.rotateId()` permet aussi une rotation explicite (par exemple après une
élévation de privilèges). Le constructeur historique `MySession(HttpSession)`
reste disponible, mais ne permet pas la rotation : utiliser l'injection ou
`MySession(HttpServletRequest)` pour bénéficier de cette protection.
`invalidate()` détruit toute la session ; ne plus réutiliser cet objet ensuite.

## Protection de tout un contrôleur

```java
@Controller
@Auth(roles = "ADMIN")
public class AdministrationController {
    @UrlMapping("/admin/dashboard")
    public String dashboard() {
        return "Administration";
    }
}
```

La règle de classe s'applique automatiquement à toutes ses routes, GET et POST,
et est héritée par les sous-classes. Les éventuelles règles `@Auth` de méthode
s'ajoutent à celle de classe : toutes doivent être satisfaites. Une méthode
`@Auth` sans rôle ne rend donc pas publique une route d'un contrôleur ADMIN.
Placer les routes publiques de connexion dans un contrôleur distinct.

## Configuration indépendante du serveur web

```java
import autumn.config.Configuration;
import java.nio.file.Path;

Configuration config = Configuration.loadResource("patient-files.properties");
String baseUrl = config.getRequired("patient.page.base-url");
String name = config.get("application.name", "Patient");
int port = config.getInt("server.port", 8080);
boolean enabled = config.getBoolean("feature.enabled", false);

Configuration external = Configuration.loadFile(Path.of("/etc/patient/application.properties"));
```

Les fichiers `.properties` sont lus en UTF-8. `loadResource` utilise le classloader
du thread (celui de `Configuration` si absent), avec un nom relatif à la racine du
classpath, sans `/` initial. `loadFile` lit uniquement le chemin fourni : aucune
recherche automatique ni priorité entre fichiers. Chaque instance est immuable
et indépendante, sans dépendance au serveur web.

Les valeurs par défaut s'appliquent seulement aux clés absentes. `getRequired`
refuse aussi les valeurs vides ou composées d'espaces. Les lectures de texte
préservent les espaces ; les conversions ignorent les espaces autour de la valeur.
Les entiers doivent tenir dans un `int` et les booléens doivent être exactement
`true` ou `false` en minuscules. Une valeur présente mais invalide provoque une
`ConfigurationException` (non vérifiée), même si un défaut est fourni.
Les erreurs indiquent la source et, pour une erreur de lecture d'une clé, son nom,
sans exposer sa valeur. Une erreur de chargement indique uniquement la source.

`AppConfig` conserve son API et son chargement explicite d'`autumn.properties`
pour `upload_path`, en utilisant désormais ce lecteur UTF-8.

## Vérification locale

```sh
mkdir -p build/classes build/test-classes
javac -parameters -cp 'lib/*' -d build/classes $(find src -name '*.java')
javac -parameters -cp 'lib/*:build/classes' -d build/test-classes tests/FrameworkFeaturesTest.java
java -cp 'lib/*:build/classes:build/test-classes' FrameworkFeaturesTest
javac -cp build/classes -d build/test-classes tests/ConfigurationTest.java
java -cp 'build/classes:build/test-classes' ConfigurationTest
```

## Conversion JSON et client HTTP

Ces utilitaires sont utilisables sans servlet. `autumn.utils.Json` utilise Gson
avec ses options par défaut ; `TypeToken` conserve les types génériques imbriqués.

```java
import autumn.utils.Json;
import com.google.gson.reflect.TypeToken;

Employe employe = Json.fromJson("{\"nom\":\"Alice\"}", Employe.class);
List<Employe> employes = Json.fromJson(json, new TypeToken<List<Employe>>() {});
String contenu = Json.toJson(employes);
```

`fromJson` accepte aussi `java.lang.reflect.Type`. Préférer `TypeToken<T>` pour
vérifier le type de retour à la compilation. Un texte JSON `null` produit `null` ;
une référence Java `null` comme texte ou type est refusée. Les erreurs de parsing
Gson sont propagées. `toJson` sérialise aussi les chaînes (avec guillemets JSON).

`autumn.http.HttpClientHelper` réutilise un client HTTP Java (Java 11 minimum).
Les appels sont synchrones, les corps texte sont lus en UTF-8 et `post` sérialise
son objet en JSON. `get` et `post` retournent le `java.net.http.HttpResponse<String>`
complet, quel que soit son statut.

```java
import autumn.http.HttpClientHelper;
import autumn.http.HttpStatusException;

HttpClientHelper client = new HttpClientHelper();
var response = client.get("https://example.org/api/employes",
    Map.of("Authorization", "Bearer " + token));
List<Employe> employes = client.getJson("https://example.org/api/employes",
    new TypeToken<List<Employe>>() {});
Employe cree = client.postJson("https://example.org/api/employes", employe, Employe.class);
```

`getJson` et `postJson` acceptent une classe ou un `TypeToken`. Pour ajouter des
en-têtes, utiliser la variante `(url, headers, typeToken)` ou
`(url, body, headers, typeToken)`. Ces méthodes refusent les statuts hors 200–299
avec `HttpStatusException` ; `getResponse()` expose le statut, les en-têtes et le
corps d'erreur sans tenter de le convertir en JSON. Un corps vide produit `null`.
Les erreurs réseau (`IOException`), interruptions (`InterruptedException`) et
erreurs de parsing restent visibles par l'appelant.

Le délai de connexion par défaut est de 10 secondes et celui des requêtes de
30 secondes. Les redirections ne sont pas suivies par défaut. Pour configurer
proxy, TLS, redirections ou délais, fournir un `java.net.http.HttpClient` et une
`Duration` strictement positive au constructeur. `send(HttpRequest)` permet les
autres méthodes HTTP et respecte les options de la requête fournie, y compris
son propre délai. Aucun nouvel ajout de dépendance n'est nécessaire au-delà de Gson.

`postForm(url, fields)` envoie une `Map<String, String>` encodée en UTF-8 avec
le type `application/x-www-form-urlencoded; charset=UTF-8`. La variante
`postForm(url, fields, headers)` accepte des en-têtes supplémentaires. Comme pour
`post`, un `Content-Type` fourni remplace celui par défaut. Les noms et valeurs
sont encodés séparément : espaces en `+`, caractères réservés et Unicode en
séquences `%XX`. Une map vide envoie un corps vide ; les clés et valeurs nulles
sont refusées. La réponse complète est retournée, quel que soit son statut.

`HttpClientHelper.checkStatus(response)` est le contrôle partagé des statuts,
également utilisé par `getJson` et `postJson`. Il retourne la même réponse pour
200–299 et lance `HttpStatusException` sinon, y compris pour les redirections.
Il peut donc être appliqué explicitement aux réponses de `send`, `get`, `post`
ou `postForm` :

```java
var response = HttpClientHelper.checkStatus(client.postForm(
    "https://example.org/login", Map.of("username", "Alice", "password", password)));
var checked = HttpClientHelper.checkStatus(client.send(request));
```

Vérification supplémentaire (serveur HTTP local uniquement) :

```sh
javac -cp 'lib/*:build/classes' -d build/test-classes tests/JsonHttpTest.java
java -cp 'lib/*:build/classes:build/test-classes' JsonHttpTest
```
