package in.lekhai.core.account_master.domain;

import in.lekhai.common.domain.ShopAwareEntity;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Ship-to address aggregate; its ledger links live in {@code ship_to_ledger} and are replaced as a whole on save.
 */
@Table("ship_to")
public class ShipTo extends ShopAwareEntity {

    @Id
    private Long id;
    private String name;
    private String address;
    private String stateId;
    private String gstin;
    private String contactPerson;
    private String phone;
    private String email;
    private String location;
    private String pincode;
    private BigDecimal distance;
    @Column("ewb_address_line1")
    private String ewbAddressLine1;
    @Column("ewb_address_line2")
    private String ewbAddressLine2;
    private Boolean isDeleted = Boolean.FALSE;

    @MappedCollection(idColumn = "ship_to_id")
    private Set<ShipToLedgerLink> ledgerLinks = new HashSet<>();

    public ShipTo() {
    }

    public List<Long> getLedgerIds() {
        return ledgerLinks.stream().map(ShipToLedgerLink::ledgerId).sorted().toList();
    }

    public void replaceLedgerIds(List<Long> ledgerIds) {
        ledgerLinks = ledgerIds.stream().map(ShipToLedgerLink::new).collect(Collectors.toCollection(HashSet::new));
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getStateId() {
        return stateId;
    }

    public void setStateId(String stateId) {
        this.stateId = stateId;
    }

    public String getGstin() {
        return gstin;
    }

    public void setGstin(String gstin) {
        this.gstin = gstin;
    }

    public String getContactPerson() {
        return contactPerson;
    }

    public void setContactPerson(String contactPerson) {
        this.contactPerson = contactPerson;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getPincode() {
        return pincode;
    }

    public void setPincode(String pincode) {
        this.pincode = pincode;
    }

    public BigDecimal getDistance() {
        return distance;
    }

    public void setDistance(BigDecimal distance) {
        this.distance = distance;
    }

    public String getEwbAddressLine1() {
        return ewbAddressLine1;
    }

    public void setEwbAddressLine1(String ewbAddressLine1) {
        this.ewbAddressLine1 = ewbAddressLine1;
    }

    public String getEwbAddressLine2() {
        return ewbAddressLine2;
    }

    public void setEwbAddressLine2(String ewbAddressLine2) {
        this.ewbAddressLine2 = ewbAddressLine2;
    }

    public Boolean getDeleted() {
        return isDeleted;
    }

    public void setDeleted(Boolean deleted) {
        isDeleted = deleted;
    }
}
