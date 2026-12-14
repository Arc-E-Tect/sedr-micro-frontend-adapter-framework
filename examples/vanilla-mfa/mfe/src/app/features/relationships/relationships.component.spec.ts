import { TestBed } from '@angular/core/testing';
import { RelationshipsComponent } from './relationships.component';
import { RelationshipsService } from './relationships.service';

describe('RelationshipsComponent: add a relationship', () => {
  it('confirms the relationship with the names that were entered and the type that Family Ties returns', async () => {
    const addRelationship = vi.fn().mockResolvedValue({
      id: '44444444-4444-4444-4444-444444444444',
      fromPersonId: '11111111-1111-1111-1111-111111111111',
      toPersonId: '22222222-2222-2222-2222-222222222222',
      type: 'parent'
    });
    await TestBed.configureTestingModule({
      imports: [RelationshipsComponent],
      providers: [{ provide: RelationshipsService, useValue: { addRelationship } }]
    }).compileComponents();
    const fixture = TestBed.createComponent(RelationshipsComponent);
    const component = fixture.componentInstance as unknown as {
      addForm: { fromFirstName: string; fromLastName: string; toFirstName: string; toLastName: string; type: string };
      addRelationship(): void;
    };
    component.addForm = { fromFirstName: ' John ', fromLastName: 'Smith', toFirstName: 'Jane', toLastName: ' Smith', type: 'Parent' };

    component.addRelationship();
    await fixture.whenStable();
    fixture.detectChanges();

    const page = fixture.nativeElement as HTMLElement;
    expect(page.querySelector('.error-banner')).toBeNull();
    expect(page.querySelector('.success-banner')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'Relationship added: John Smith → parent → Jane Smith'
    );
  });
});
