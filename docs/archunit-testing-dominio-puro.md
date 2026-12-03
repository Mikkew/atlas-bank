# ArchUnit y Testing de Dominio Puro en Atlas Bank

> Guía para entender qué son, por qué importan y **cómo se aplican en este repositorio**.

---

## Índice

1. [Resumen](#1-resumen)
2. [ArchUnit](#2-archunit)
3. [Testing de Dominio Puro](#3-testing-de-dominio-puro)
4. [Cómo se complementan](#4-cómo-se-complementan)
5. [Cómo ejecutar las pruebas](#5-cómo-ejecutar-las-pruebas)
6. [Pendientes](#6-pendientes)
7. [Checklist para nuevo código](#7-checklist-para-nuevo-código)

---

## 1. Resumen

| | ArchUnit | Testing de Dominio Puro |
|---|---|---|
| **Pregunta que responde** | ¿El código respeta la arquitectura? | ¿El negocio se comporta correctamente? |
| **Qué analiza** | Paquetes, clases y sus dependencias | Reglas dentro de entidades, value objects y servicios de dominio |
| **Ejemplo de fallo** | El dominio importa una clase de Spring | Se permite retirar más dinero del disponible |
| **Necesita Spring o base de datos** | No | No |
| **Ubicación** | `src/test/java/.../archtest` | `src/test/java/.../domain` |

---

## 2. ArchUnit

### 2.1 ¿Qué es?

[ArchUnit](https://www.archunit.org/) es una librería de Java para **escribir reglas de arquitectura como pruebas automáticas**. Analiza el bytecode compilado y comprueba quién depende de quién, en qué paquete vive cada clase, cómo se llama, si hay ciclos, etc.

No levanta la aplicación ni ejecuta la lógica: solo inspecciona la estructura.

### 2.2 ¿Por qué es importante?

En la [arquitectura hexagonal](arquitectura-hexagonal.md) la regla central es que las dependencias apuntan hacia el dominio:

```
infrastructure  ──►  application  ──►  domain
```

Java no impide romperla. Basta un `import` equivocado para que el dominio quede atado a la infraestructura, y el programa seguirá compilando y funcionando.

| Sin ArchUnit | Con ArchUnit |
|---|---|
| Las reglas viven en un documento o en la memoria del equipo | Las reglas son código que se ejecuta con `mvn test` |
| Las violaciones se detectan en la revisión de código, o nunca | La prueba falla en cuanto aparece la violación |
| La arquitectura se degrada poco a poco | La arquitectura se mantiene mientras las pruebas pasen |
| Quien llega al proyecto debe adivinar las convenciones | El mensaje `because(...)` explica el motivo de cada regla |

En este proyecto, al introducir ArchUnit se corrigieron violaciones reales: `FraudValidator` pasó a la capa de aplicación, el mapeo desde el request salió de `CreateAccountCommand` y se quitó `@Service` de `TransferDomainService`.

### 2.3 Dependencia

```xml
<dependency>
    <groupId>com.tngtech.archunit</groupId>
    <artifactId>archunit-junit5</artifactId>
    <version>1.5.1</version>
    <scope>test</scope>
</dependency>
```

### 2.4 Anatomía de una regla

```java
@AnalyzeClasses(
        packages = "com.atlas.bank.atlas_bank",          // qué se analiza
        importOptions = ImportOption.DoNotIncludeTests.class  // se ignoran las pruebas
)
public class HexagonalArchitectureTest {

    @ArchTest
    static final ArchRule domain_should_not_depend_on_infrastructure =
            noClasses()
                    .that().resideInAPackage("..domain..")                 // sujeto
                    .should().dependOnClassesThat()                        // condición
                    .resideInAPackage("..infrastructure..")
                    .because("El dominio es el núcleo puro");              // motivo
}
```

En los patrones de paquete, `..` significa "cualquier número de subpaquetes".

### 2.5 Reglas del proyecto

| Clase | Regla |
|---|---|
| `HexagonalArchitectureTest` | `domain` no depende de `infrastructure` |
| | `domain` no depende de `application` |
| | `application` no depende de `infrastructure` |
| | `domain` no depende de `org.springframework` |
| `SecurityIsolationTest` | `domain` no depende de Spring Security |
| | `application` no depende de Spring Security |
| `NamingConventionTest` | Las clases `*Controller` viven en `infrastructure.adapter.in.rest` |
| | Las clases `*UseCase` viven en `application.port.in` |
| | Todo lo que está en `application.port.in` es una interfaz |
| | Todo lo que está en `application.port.out` es una interfaz |
| `NoCyclicDependenciesTest` | No hay ciclos entre los módulos de `domain.model` |
| | No hay ciclos entre `domain`, `application` e `infrastructure` |

### 2.6 Qué hacer cuando una regla falla

1. Lee el mensaje: indica la clase, la línea de la dependencia y el motivo.
2. Corrige el diseño. Lo habitual es definir un puerto (interfaz), mover la clase a su capa o mover la configuración a `infrastructure/config`.
3. Cambia la regla solo si la decisión de arquitectura cambió, y documenta por qué.

---

## 3. Testing de Dominio Puro

### 3.1 ¿Qué es?

Es **probar las reglas del negocio usando solo objetos Java**, sin contexto de Spring, base de datos, servidor web ni servicios externos. La prueba crea objetos, invoca un comportamiento y verifica el resultado.

Es posible porque el [modelo de dominio](domain-driven-design.md) concentra las reglas y no depende del framework.

### 3.2 ¿Por qué es importante?

- **Velocidad:** las pruebas de dominio corren en milisegundos; la prueba que levanta el contexto de Spring tarda segundos. Al ser rápidas, se ejecutan constantemente.
- **Precisión:** si fallan, el problema está en la regla de negocio, no en la configuración ni en la red.
- **Estabilidad:** cambiar de base de datos, de proveedor de seguridad o de versión del framework no debería obligar a reescribirlas.
- **Documentación viva:** cada `@DisplayName` describe una regla del banco en lenguaje del negocio.
- **Diseño:** si una regla es difícil de probar sin mocks o sin Spring, suele estar en el lugar equivocado.
- **Riesgo:** en un banco, un error en saldos o monedas cuesta dinero. Estas reglas son las que más conviene proteger.

### 3.3 Comparación con una prueba de integración

| | Dominio puro | Integración (`@SpringBootTest`) |
|---|---|---|
| Arranca Spring | No | Sí |
| Dependencias externas | Ninguna | Según la configuración |
| Qué verifica | Reglas de negocio | Que las piezas estén bien conectadas |
| Cantidad recomendada | Muchas | Pocas y enfocadas |

No se sustituyen: las de dominio no detectan un bean mal configurado o un mapeo JPA incorrecto.

### 3.4 Pruebas del proyecto

| Clase | Qué protege |
|---|---|
| `AccountDomainTest` | Depósito, retiro, fondos insuficientes, depósito negativo, valores por defecto |
| `MoneyDomainTest` | Suma, rechazo de monedas distintas, montos negativos, comparaciones, `Money.zero` |
| `EmailDomainTest` | Formato válido, normalización a minúsculas, formato inválido, valor nulo |

### 3.5 Ejemplo: Arrange, Act, Assert

```java
@Test
@DisplayName("Debe rechazar retiro cuando no hay fondos suficientes")
void shouldRejectWithdrawWhenInsufficientFunds() {
    // Arrange: preparar el estado
    Account account = createAccountWithBalance(new BigDecimal("100"));
    Money withdrawal = Money.of(new BigDecimal("500"), Currency.MXN);

    // Act y Assert: ejecutar y comprobar la regla
    assertThrows(InsufficientFundsException.class,
            () -> account.withdraw(withdrawal));
}
```

No hay `@SpringBootTest`, `@Autowired` ni mocks.

### 3.6 Buenas prácticas

- Una regla de negocio por prueba.
- Nombrar la prueba por el comportamiento esperado, no por el método.
- Probar los casos de rechazo y los límites, no solo el camino feliz.
- Verificar también que una operación rechazada **no modifica** el estado.
- Usar métodos auxiliares (como `createAccountWithBalance`) para no repetir la preparación.
- Usar objetos de dominio reales en lugar de mocks.
- Crear los `BigDecimal` desde `String` (`new BigDecimal("0.10")`), no desde `double`.

---

## 4. Cómo se complementan

```
ArchUnit  ──► mantiene el dominio aislado del framework
                        │
                        ▼
          el dominio se puede probar con Java puro
                        │
                        ▼
Pruebas de dominio ──► verifican que las reglas del negocio se cumplan
```

ArchUnit protege la **estructura**; las pruebas de dominio protegen el **comportamiento**. Una arquitectura limpia con reglas erróneas no sirve, y unas reglas correctas atadas al framework son caras de probar y de cambiar.

"Dominio puro" en este proyecto significa sin dependencias de Spring, de la aplicación ni de la infraestructura. El dominio sí usa Lombok, que genera código en compilación.

---

## 5. Cómo ejecutar las pruebas

```bash
# Todas las pruebas
./mvnw test

# Solo arquitectura
./mvnw test -Dtest='com.atlas.bank.atlas_bank.archtest.*Test'

# Solo dominio
./mvnw test -Dtest='*DomainTest'
```

---

## 6. Pendientes

Huecos de cobertura que conviene cerrar:

- `TransferDomainService` no tiene pruebas propias (débito con comisión, abono sin comisión, fondos insuficientes).
- `Account.withdraw` no tiene prueba para montos negativos.
- `Money.substract` no tiene prueba directa.
- ArchUnit impide que `application` dependa de Spring Security, pero no del resto de Spring.
- La regla "el dominio no depende de Spring" no cubre otras librerías de infraestructura, como `jakarta.persistence`.

Ejemplo de la primera prueba pendiente (todavía no está en el repositorio):

```java
@Test
@DisplayName("La comisión se cobra al origen y no se abona al destino")
void shouldChargeFeeToSource() {
    Account from = createAccountWithBalance(new BigDecimal("1000"));
    Account to = createAccountWithBalance(new BigDecimal("0"));

    new TransferDomainService()
            .transfer(from, to, new BigDecimal("100"), new BigDecimal("5"));

    assertEquals(Money.of(new BigDecimal("895"), Currency.MXN), from.getBalance());
    assertEquals(Money.of(new BigDecimal("100"), Currency.MXN), to.getBalance());
}
```

---

## 7. Checklist para nuevo código

- [ ] ¿La regla de negocio vive en el dominio?
- [ ] ¿Tiene una prueba de dominio sin Spring, con caso válido y casos de rechazo?
- [ ] ¿El dominio sigue sin importar nada de `application`, `infrastructure` o Spring?
- [ ] ¿Controllers, use cases y puertos están en su paquete?
- [ ] Si hay una decisión de arquitectura nueva, ¿tiene su regla ArchUnit con `because(...)`?
- [ ] ¿`./mvnw test` pasa completo?
