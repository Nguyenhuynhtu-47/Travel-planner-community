package Travel_Planner.Travel_Planner.unit.database;

import Travel_Planner.Travel_Planner.model.Activity;
import Travel_Planner.Travel_Planner.model.AdministrativeArea;
import Travel_Planner.Travel_Planner.model.AnnouncementRead;
import Travel_Planner.Travel_Planner.model.ConversationReadState;
import Travel_Planner.Travel_Planner.model.Favorite;
import Travel_Planner.Travel_Planner.model.ItineraryPlace;
import Travel_Planner.Travel_Planner.model.NotificationActor;
import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.Post;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.UserIdentity;
import Travel_Planner.Travel_Planner.model.UserMessagingSettings;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class EntityRelationshipAndConstraintContractTest {

    @Test
    void compositeAndSharedKeysRemainMappedThroughEmbeddedIdsAndMapsId() throws Exception {
        assertNotNull(AnnouncementRead.class.getDeclaredField("id").getAnnotation(EmbeddedId.class));
        assertNotNull(ConversationReadState.class.getDeclaredField("id").getAnnotation(EmbeddedId.class));
        assertNotNull(UserMessagingSettings.class.getDeclaredField("userId").getAnnotation(jakarta.persistence.Id.class));
        assertNotNull(UserMessagingSettings.class.getDeclaredField("user").getAnnotation(MapsId.class));
        assertNotNull(AnnouncementRead.class.getDeclaredField("announcement").getAnnotation(MapsId.class));
        assertNotNull(AnnouncementRead.class.getDeclaredField("user").getAnnotation(MapsId.class));
        assertNotNull(ConversationReadState.class.getDeclaredField("conversation").getAnnotation(MapsId.class));
        assertNotNull(ConversationReadState.class.getDeclaredField("user").getAnnotation(MapsId.class));
    }

    @Test
    void ormCascadeAndDatabaseCascadeMetadataRemainDistinctAndExplicit() throws Exception {
        OneToOne activityObject = Activity.class.getDeclaredField("contentObject").getAnnotation(OneToOne.class);
        assertArrayEquals(new CascadeType[]{CascadeType.PERSIST}, activityObject.cascade());

        OneToOne postObject = Post.class.getDeclaredField("contentObject").getAnnotation(OneToOne.class);
        assertEquals(Set.of(CascadeType.PERSIST, CascadeType.REMOVE), Arrays.stream(postObject.cascade()).collect(Collectors.toSet()));

        OneToMany areaChildren = AdministrativeArea.class.getDeclaredField("children").getAnnotation(OneToMany.class);
        assertArrayEquals(new CascadeType[]{CascadeType.ALL}, areaChildren.cascade());
        OneToMany providerMappings = Place.class.getDeclaredField("providerMappings").getAnnotation(OneToMany.class);
        assertArrayEquals(new CascadeType[]{CascadeType.ALL}, providerMappings.cascade());
        assertTrue(providerMappings.orphanRemoval());

        OnDelete databaseDelete = NotificationActor.class.getDeclaredField("notification").getAnnotation(OnDelete.class);
        assertNotNull(databaseDelete);
        assertEquals(OnDeleteAction.CASCADE, databaseDelete.action());
    }

    @Test
    void representativeUniqueKeysAreNotAccidentallyWeakened() throws Exception {
        assertTrue(User.class.getDeclaredField("username").getAnnotation(Column.class).unique());
        assertTrue(User.class.getDeclaredField("email").getAnnotation(Column.class).unique());
        assertTrue(User.class.getDeclaredField("handle").getAnnotation(Column.class).unique());
        assertTrue(Arrays.stream(UserIdentity.class.getAnnotation(Table.class).uniqueConstraints())
                .anyMatch(constraint -> constraint.name().equals("uk_user_identities_provider_subject")
                        && Arrays.equals(constraint.columnNames(), new String[]{"provider", "provider_subject"})));
        assertTrue(Arrays.stream(Favorite.class.getAnnotation(Table.class).uniqueConstraints())
                .anyMatch(constraint -> Arrays.equals(constraint.columnNames(), new String[]{"user_id", "itinerary_id"})));
        assertTrue(Arrays.stream(ItineraryPlace.class.getAnnotation(Table.class).uniqueConstraints())
                .anyMatch(constraint -> Arrays.equals(constraint.columnNames(), new String[]{"itinerary_id", "place_id"})));
    }

    @Test
    void nullableActivityPlaceRelationshipIsNotChangedByNormalization() throws Exception {
        JoinColumn join = Activity.class.getDeclaredField("place").getAnnotation(JoinColumn.class);
        assertEquals("canonical_place_id", join.name());
        assertTrue(join.nullable());
        assertEquals(0, Activity.class.getDeclaredField("place").getAnnotation(ManyToOne.class).cascade().length);
    }
}
